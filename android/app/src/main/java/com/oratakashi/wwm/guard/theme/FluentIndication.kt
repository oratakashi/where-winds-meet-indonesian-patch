package com.oratakashi.wwm.guard.theme

import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.HoverInteraction
import androidx.compose.foundation.interaction.Interaction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** WinUI's feedback: a faint fill for touch and mouse, a frame for the keyboard. */
data class FluentIndication(private val color: Color) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = Node(interactionSource, color)

    private class Node(private val source: InteractionSource, private val color: Color) : Modifier.Node(), DrawModifierNode {
        private val active = mutableSetOf<Interaction>()

        override fun onAttach() {
            coroutineScope.launch {
                source.interactions.collect {
                    when (it) {
                        is PressInteraction.Press, is HoverInteraction.Enter, is FocusInteraction.Focus -> active += it
                        is PressInteraction.Release -> active -= it.press
                        is PressInteraction.Cancel -> active -= it.press
                        is HoverInteraction.Exit -> active -= it.enter
                        is FocusInteraction.Unfocus -> active -= it.focus
                    }
                    invalidateDraw()
                }
            }
        }

        override fun onDetach() = active.clear()

        override fun ContentDrawScope.draw() {
            drawContent()
            val round = 4.dp.toPx()
            if (active.any { it is PressInteraction.Press || it is HoverInteraction.Enter }) {
                drawRoundRect(color.copy(alpha = 0.05f), cornerRadius = CornerRadius(round))
            }
            if (active.any { it is FocusInteraction.Focus }) {
                val line = 2.dp.toPx()
                drawRoundRect(
                    color, Offset(line / 2, line / 2), Size(size.width - line, size.height - line),
                    CornerRadius(round), Stroke(line),
                )
            }
        }
    }
}
