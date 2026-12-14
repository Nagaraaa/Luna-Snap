package me.rhunk.snapenhance.core.features.impl.ui

import me.rhunk.snapenhance.core.ui.menu.luna.ToolMenu
import me.rhunk.snapenhance.core.ui.menu.luna.ToolSection
import android.annotation.SuppressLint
import android.app.AlertDialog
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import me.rhunk.snapenhance.common.scripting.ui.EnumScriptInterface
import me.rhunk.snapenhance.common.scripting.ui.InterfaceManager
import me.rhunk.snapenhance.common.scripting.ui.ScriptInterface
import me.rhunk.snapenhance.common.ui.createComposeAlertDialog
import me.rhunk.snapenhance.core.event.events.impl.AddViewEvent
import me.rhunk.snapenhance.core.features.Feature
import me.rhunk.snapenhance.core.features.impl.messaging.Messaging
import me.rhunk.snapenhance.core.util.ktx.getId


data class ComposableMenu(
    val title: String,
    val filter: (conversationId: String) -> Boolean,
    val composable: @Composable (alertDialog: AlertDialog, conversationId: String) -> Unit,
)

class ConversationToolbox : Feature("Conversation Toolbox") {
    private val composableList = mutableListOf<ComposableMenu>()
    private val expandedComposableCache = mutableStateMapOf<String, Boolean>()

    fun addComposable(title: String, filter: (conversationId: String) -> Boolean = { true }, composable: @Composable (alertDialog: AlertDialog, conversationId: String) -> Unit) {
        composableList.add(
            ComposableMenu(title, filter, composable)
        )
    }

    @SuppressLint("SetTextI18n")
    override fun init() {
        onNextActivityCreate {
            val oldToolBoxAddView = context.config.scripting.oldToolBoxAddView.get()

            if (oldToolBoxAddView) {
                val defaultInputBarId = context.resources.getId("default_input_bar")
                context.event.subscribe(AddViewEvent::class) { event ->
                    if (event.view.id != defaultInputBarId) return@subscribe
                    if (composableList.isEmpty()) return@subscribe

                    (event.view as ViewGroup).addView(FrameLayout(event.view.context).apply {
                        layoutParams = LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            (52 * context.resources.displayMetrics.density).toInt(),
                        ).apply {
                            gravity = Gravity.BOTTOM
                        }
                        setPadding(25, 0, 25, 0)

                        addView(TextView(event.view.context).apply {
                            layoutParams = FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                            ).apply {
                                gravity = Gravity.CENTER_VERTICAL
                            }
                            setOnClickListener {
                                openToolbox()
                            }
                            textSize = 21f
                            text = "\uD83E\uDDF0"
                        })
                    })
                }
            } else {
                context.event.subscribe(AddViewEvent::class) { event ->
                    if (composableList.isEmpty()) return@subscribe
                    val chatInputBar by getChatInputBar(event) ?: return@subscribe

                    chatInputBar?.addView(FrameLayout(event.view.context).apply {
                        layoutParams = LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            (52 * context.resources.displayMetrics.density).toInt(),
                        ).apply {
                            gravity = Gravity.BOTTOM
                        }
                        setPadding(25, 0, 25, 0)

                        addView(TextView(event.view.context).apply {
                            layoutParams = FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                            ).apply {
                                gravity = Gravity.CENTER_VERTICAL
                            }
                            setOnClickListener {
                                openToolbox()
                            }
                            textSize = 21f
                            text = "\uD83E\uDDF0"
                        })
                    })
                }
            }

            context.scriptRuntime.eachModule {
                val interfaceManager = getBinding(InterfaceManager::class)?.takeIf {
                    it.hasInterface(EnumScriptInterface.CONVERSATION_TOOLBOX)
                } ?: return@eachModule
                addComposable("\uD83D\uDCDC ${moduleInfo.displayName}") { alertDialog, conversationId ->
                    ScriptInterface(remember {
                        interfaceManager.buildInterface(EnumScriptInterface.CONVERSATION_TOOLBOX, mapOf(
                            "alertDialog" to alertDialog,
                            "conversationId" to conversationId,
                        ))
                    } ?: return@addComposable)
                }
            }
        }
    }

    internal fun hasTools(conversationId: String): Boolean =
        composableList.any { runCatching { it.filter(conversationId) }.getOrDefault(false) }

    internal fun openToolbox() {
        val openedConversationId = context.feature(Messaging::class).openedConversationUUID?.toString() ?: run {
            context.shortToast(context.translation["luna_menu.open_chat"])
            return
        }

        createComposeAlertDialog(context.mainActivity!!) { alertDialog ->
            ToolMenu(context.translation::get, onClose = { alertDialog.dismiss() }) {
                composableList.reversed().forEach { (title, filter, composable) ->
                    if (!filter(openedConversationId)) return@forEach
                    ToolSection(title, expandedComposableCache[title] == true, toggle = {
                        expandedComposableCache[title] = !(expandedComposableCache[title] ?: false)
                    }) {
                        runCatching {
                            composable(alertDialog, openedConversationId)
                        }.onFailure { throwable ->
                            Text(context.translation["luna_menu.unavailable"])
                            context.log.error("Failed to load composable: ${throwable.message}", throwable)
                        }
                    }
                }
            }
        }.show()
    }
}
