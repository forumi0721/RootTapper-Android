package kr.stonecold.roottapper.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kr.stonecold.roottapper.model.TapConfig
import kr.stonecold.roottapper.model.TapPoint

@Composable
fun SettingsScreen(
    config: TapConfig,
    onSave: (TapConfig) -> Unit,
    onBack: () -> Unit,
    onPick: (TapConfig) -> Unit,
    onPickImage: (TapConfig) -> Unit,
    modifier: Modifier = Modifier,
) {
    var countText by remember(config.count) { mutableStateOf(config.count.toString()) }
    var intervalText by remember(config.intervalMs) { mutableStateOf(config.intervalMs.toString()) }
    val xInputs = remember(config.points) {
        mutableStateListOf(*config.points.map { it.x.toString() }.toTypedArray())
    }
    val yInputs = remember(config.points) {
        mutableStateListOf(*config.points.map { it.y.toString() }.toTypedArray())
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "연타 간격 및 좌표 설정",
            style = MaterialTheme.typography.titleMedium,
        )

        OutlinedTextField(
            value = intervalText,
            onValueChange = { value -> intervalText = value.filter { it.isDigit() } },
            label = { Text("클릭 간격 (ms, 최소 10)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        OutlinedTextField(
            value = countText,
            onValueChange = { countText = it.filter(Char::isDigit) },
            label = { Text("지점 수 (1~${TapConfig.MAX_POINTS})") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            isError = countText.toIntOrNull() !in 1..TapConfig.MAX_POINTS,
            modifier = Modifier.fillMaxWidth(),
        )
        val count = countText.toIntOrNull()?.coerceIn(1, TapConfig.MAX_POINTS) ?: config.count
        fun editedConfig(): TapConfig = config.copy(
            count = count,
            intervalMs = intervalText.toLongOrNull()?.coerceAtLeast(10L) ?: config.intervalMs,
            points = List(count) { index ->
                val fallback = config.points.getOrElse(index) { TapConfig.defaultPoint(index) }
                TapPoint(xInputs.getOrNull(index)?.toIntOrNull() ?: fallback.x, yInputs.getOrNull(index)?.toIntOrNull() ?: fallback.y)
            },
        )
        OutlinedButton(
            onClick = { onPick(editedConfig()) },
            enabled = countText.toIntOrNull() in 1..TapConfig.MAX_POINTS,
            modifier = Modifier.fillMaxWidth(),
        ) { Text("화면에서 좌표 선택 (Pick)") }

        OutlinedButton(
            onClick = { onPickImage(editedConfig()) },
            enabled = countText.toIntOrNull() in 1..TapConfig.MAX_POINTS,
            modifier = Modifier.fillMaxWidth(),
        ) { Text("이미지에서 좌표 선택") }

        for (index in 0 until count) {
            while (xInputs.size <= index) {
                val point = TapConfig.defaultPoint(xInputs.size)
                xInputs.add(point.x.toString())
                yInputs.add(point.y.toString())
            }
            val title = "지점 ${index + 1}"
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = xInputs[index],
                    onValueChange = { value -> xInputs[index] = value.filter { it.isDigit() } },
                    label = { Text("X") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = yInputs[index],
                    onValueChange = { value -> yInputs[index] = value.filter { it.isDigit() } },
                    label = { Text("Y") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedButton(
                onClick = onBack,
                modifier = Modifier.weight(1f),
            ) {
                Text("취소")
            }
            Button(
                onClick = {
                    onSave(editedConfig())
                    onBack()
                },
                enabled = countText.toIntOrNull() in 1..TapConfig.MAX_POINTS,
                modifier = Modifier.weight(1f),
            ) {
                Text("저장")
            }
        }
    }
}
