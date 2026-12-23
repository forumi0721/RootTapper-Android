package kr.stonecold.roottapper.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

@Composable
fun TestScreen(onBack: () -> Unit, onPickImage: () -> Unit, modifier: Modifier = Modifier) {
    var count by remember { mutableIntStateOf(0) }
    var position by remember { mutableStateOf<Offset?>(null) }
    val color = MaterialTheme.colorScheme.primary
    Column(modifier.fillMaxSize().padding(16.dp)) {
        Text("화면을 터치하거나 플로팅 버튼으로 자동 터치를 재개하세요. 터치 횟수: $count")
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("뒤로") }
        OutlinedButton(onClick = onPickImage, modifier = Modifier.fillMaxWidth()) { Text("이미지 배경으로 테스트") }
        Box(Modifier.weight(1f).fillMaxWidth().pointerInput(Unit) {
            detectTapGestures { position = it; count++ }
        }) {
            Canvas(Modifier.fillMaxSize()) {
                position?.let { drawCircle(color, radius = 30.dp.toPx(), center = it, alpha = 0.7f) }
            }
        }
    }
}
