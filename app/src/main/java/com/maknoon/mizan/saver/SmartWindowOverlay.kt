package com.maknoon.mizan.saver

import android.content.Context
import android.graphics.PixelFormat
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.maknoon.mizan.R
import com.maknoon.mizan.app.AppLanguage
import com.maknoon.mizan.app.LocalizedDirection
import com.maknoon.mizan.core.designsystem.theme.MizanTheme
import com.maknoon.mizan.core.domain.format.isolateFirstStrong
import com.maknoon.mizan.core.domain.saver.TEMPORARY_DURATIONS_MINUTES
import com.maknoon.mizan.ui.apps.AppIcon

/** What the operator chose on the floating card. */
sealed interface SmartWindowChoice {
    data object Session : SmartWindowChoice

    data class Temporary(val minutes: Int) : SmartWindowChoice

    data object Permanent : SmartWindowChoice

    data object KeepBlocked : SmartWindowChoice
}

/**
 * The floating card from docs/16 §2, drawn over the app that was just blocked.
 *
 * This is the one place in Mizan that draws outside its own window, and it is deliberately the
 * least trusted code in the app: every failure here — the permission revoked between the toggle
 * and the tap, an OEM that refuses the window, a recomposer that will not attach — must end in
 * "show the notification instead", never in a crash of the service that carries the firewall.
 * That is why [show] answers with a boolean and why the caller always has a second surface ready.
 *
 * The window is `FLAG_NOT_FOCUSABLE` on purpose: the app underneath keeps focus, so its back
 * button and its keyboard still work while the card is up. Nothing is trapped behind an overlay
 * the operator did not ask for.
 */
class SmartWindowOverlay(private val context: Context) {

    private val windowManager: WindowManager? =
        context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager

    private var attachedView: View? = null
    private var attachedOwner: OverlayLifecycleOwner? = null

    fun canDraw(): Boolean = Settings.canDrawOverlays(context)

    fun isShowing(): Boolean = attachedView != null

    fun show(
        packageName: String,
        label: String,
        onChoice: (SmartWindowChoice) -> Unit,
    ): Boolean {
        if (!canDraw()) return false
        val manager = windowManager ?: return false
        dismiss()

        val owner = OverlayLifecycleOwner()
        // The card is drawn from a service, so it has no activity context to inherit either the
        // operator's language or a view-model store from. Both are attached explicitly: the
        // localised context makes the strings follow the in-app language, and the three owners
        // are what ComposeView requires before it is attached to the window manager.
        val view = ComposeView(AppLanguage.localized(context)).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setContent {
                LocalizedDirection {
                    MizanTheme(darkTheme = true, dynamicColor = false) {
                        SmartWindowCard(
                            packageName = packageName,
                            label = label,
                            onChoice = onChoice,
                        )
                    }
                }
            }
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.BOTTOM
        }

        // RESUMED before the view is attached, so the first composition already has a state to
        // attach its recomposer to.
        owner.resume()
        return try {
            manager.addView(view, params)
            attachedView = view
            attachedOwner = owner
            true
        } catch (e: Exception) {
            // A refused window is a permission problem, not a code problem: fall back to the
            // notification, which the caller posts when this returns false.
            owner.destroy()
            runCatching { manager.removeViewImmediate(view) }
            false
        }
    }

    fun dismiss() {
        val view = attachedView
        val owner = attachedOwner
        attachedView = null
        attachedOwner = null
        if (view != null) runCatching { windowManager?.removeViewImmediate(view) }
        owner?.destroy()
    }

    /**
     * A lifecycle for the overlay's composition.
     *
     * `ComposeView` attaches its recomposer to whatever `ViewTreeLifecycleOwner` the view carries,
     * and a service carries none. Without this the view would throw on the first frame — inside
     * the firewall's process, which is the last place a UI problem should land.
     */
    private class OverlayLifecycleOwner : LifecycleOwner, SavedStateRegistryOwner, ViewModelStoreOwner {

        private val registry = LifecycleRegistry(this)
        private val savedState = SavedStateRegistryController.create(this)
        private val store = ViewModelStore()

        override val lifecycle: Lifecycle get() = registry

        override val savedStateRegistry: SavedStateRegistry get() = savedState.savedStateRegistry

        override val viewModelStore: ViewModelStore get() = store

        fun resume() {
            savedState.performRestore(null)
            registry.currentState = Lifecycle.State.RESUMED
        }

        fun destroy() {
            runCatching { registry.currentState = Lifecycle.State.DESTROYED }
            store.clear()
        }
    }
}

@Composable
internal fun SmartWindowCard(
    packageName: String,
    label: String,
    onChoice: (SmartWindowChoice) -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 10.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppIcon(packageName = packageName)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = isolateFirstStrong(label),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = stringResource(R.string.smart_window_blocked_now),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Icon(
                    painter = painterResource(R.drawable.ic_shield),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.error,
                )
            }

            Text(
                text = stringResource(R.string.smart_window_offer_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            // The four actions of docs/16 §2, ordered by how long they last: one exit, one timer,
            // one decision, one refusal. The shortest commitment is the widest button.
            Button(
                onClick = { onChoice(SmartWindowChoice.Session) },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Text(text = stringResource(R.string.smart_window_action_session))
            }
            Text(
                text = stringResource(R.string.smart_window_session_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.smart_window_temporary_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TEMPORARY_DURATIONS_MINUTES.forEach { minutes ->
                    OutlinedButton(
                        onClick = { onChoice(SmartWindowChoice.Temporary(minutes)) },
                        modifier = Modifier.heightIn(min = 44.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.smart_window_minutes, minutes),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = { onChoice(SmartWindowChoice.Permanent) },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                ) {
                    Text(text = stringResource(R.string.smart_window_action_permanent))
                }
                TextButton(
                    onClick = { onChoice(SmartWindowChoice.KeepBlocked) },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                ) {
                    Text(
                        text = stringResource(R.string.smart_window_action_keep_blocked),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
