package kr.stonecold.roottapper.ui

import android.graphics.ImageDecoder
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kr.stonecold.roottapper.model.TapConfig
import kr.stonecold.roottapper.model.TapPoint

@Composable
fun ImageTouchScreen(uri: Uri, config: TapConfig?, onSave: (TapConfig) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val bitmap by produceState<android.graphics.Bitmap?>(null, uri) {
        value = withContext(Dispatchers.IO) {
            runCatching { ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) }.getOrNull()
        }
    }
    var edited by remember(config) { mutableStateOf(config) }
    var index by remember { mutableIntStateOf(0) }
    var count by remember { mutableIntStateOf(0) }
    var last by remember { mutableStateOf<Offset?>(null) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    BackHandler(onBack = onBack)

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        bitmap?.let { image ->
            Image(image.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
            Canvas(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInWindow() }.pointerInput(edited, origin) {
                detectTapGestures { position ->
                    last = position
                    count++
                    edited?.let { current ->
                        val points = current.points.toMutableList()
                        points[index] = TapPoint((position.x + origin.x).toInt(), (position.y + origin.y).toInt())
                        edited = current.copy(points = points)
                        index = (index + 1) % current.count
                    }
                }
            }) {
                val points = edited?.points?.take(edited!!.count)
                if (points != null) {
                    points.forEach { point ->
                        drawCircle(Color.Yellow, 14.dp.toPx(), Offset(point.x - origin.x, point.y - origin.y), alpha = 0.8f)
                    }
                } else {
                    last?.let { drawCircle(Color.Yellow, 14.dp.toPx(), it, alpha = 0.8f) }
                }
            }
        }
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color.Black.copy(alpha = 0.8f))
                .navigationBarsPadding().padding(12.dp),
        ) {
            Text(
                if (bitmap == null) "이미지를 불러오는 중이거나 열 수 없습니다." else if (edited == null) "터치 횟수: $count" else "지점 ${index + 1}/${edited!!.count}을 터치하세요",
                color = Color.White,
                style = MaterialTheme.typography.bodyMedium,
            )
            Text("화면과 같은 비율의 스크린샷을 사용하세요.", color = Color.White, style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onBack, modifier = Modifier.weight(1f)) { Text("뒤로") }
                if (edited != null) {
                    Button(onClick = { edited?.let(onSave) }, enabled = bitmap != null, modifier = Modifier.weight(1f)) { Text("저장") }
                }
            }
        }
    }
}
