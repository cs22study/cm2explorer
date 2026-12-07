package com.cs22study.cm2explorer.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.cs22study.cm2explorer.core.gesture.GestureMatchResult
import com.cs22study.cm2explorer.core.gesture.GesturePoint
import com.cs22study.cm2explorer.core.gesture.GestureRecognizer

/**
 * Full-screen translucent gesture pad allowing users to draw '一', 'O', or custom strokes.
 */
@Composable
fun GesturePadOverlay(
    recognizer: GestureRecognizer,
    hintText: String = "畫「一」跳帳號分類區 ｜ 畫「O」跳目標 files 資料夾",
    onDismiss: () -> Unit,
    onGestureMatched: (GestureMatchResult) -> Unit,
) {
    val points = remember { mutableStateListOf<GesturePoint>() }
    var statusText by remember { mutableStateOf("請在下方藍色區域一筆畫出手勢") }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xCC0D1B2A))
                .padding(16.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1565C0)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "手勢快捷畫板",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = hintText,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFE3F2FD),
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(0xFFFFD54F),
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(vertical = 12.dp)
                        .background(Color(0x33FFFFFF), MaterialTheme.shapes.large)
                        .pointerInput(recognizer) {
                            detectDragGestures(
                                onDragStart = { start ->
                                    points.clear()
                                    points.add(GesturePoint(start.x, start.y))
                                    statusText = "繪製中..."
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    val pos = change.position
                                    points.add(GesturePoint(pos.x, pos.y))
                                },
                                onDragEnd = {
                                    when (val result = recognizer.recognize(points.toList())) {
                                        is GestureMatchResult.BuiltIn -> {
                                            statusText = "辨識成功：「${result.gesture.symbol}」(${result.gesture.description})"
                                            onGestureMatched(result)
                                        }
                                        is GestureMatchResult.Custom -> {
                                            statusText = "辨識成功：「${result.template.label}」"
                                            onGestureMatched(result)
                                        }
                                        GestureMatchResult.Unrecognized -> {
                                            statusText = "未辨識出有效手勢，請畫大一點再試一次"
                                        }
                                    }
                                },
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        if (points.size >= 2) {
                            val path = Path().apply {
                                moveTo(points.first().x, points.first().y)
                                for (i in 1 until points.size) {
                                    lineTo(points[i].x, points[i].y)
                                }
                            }
                            drawPath(
                                path = path,
                                color = Color(0xFF4FC3F7),
                                style = Stroke(
                                    width = 14f,
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round,
                                ),
                            )
                            drawCircle(
                                color = Color(0xFFFFCA28),
                                radius = 14f,
                                center = Offset(points.first().x, points.first().y),
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            points.clear()
                            statusText = "已清除筆畫，請重新繪製"
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("清除重畫", color = Color.White)
                    }
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("關閉")
                    }
                }
            }
        }
    }
}
