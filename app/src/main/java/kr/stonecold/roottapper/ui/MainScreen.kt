package kr.stonecold.roottapper.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.ui.res.painterResource
import kr.stonecold.roottapper.R
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kr.stonecold.roottapper.data.ProfileState
import kr.stonecold.roottapper.model.TapConfig
import kr.stonecold.roottapper.model.TapperStatus

@Composable
fun MainScreen(
    config: TapConfig,
    profileState: ProfileState,
    onSelectProfile: (String) -> Unit,
    onAddProfile: (String) -> Boolean,
    onDeleteProfile: () -> Unit,
    status: TapperStatus,
    errorMessage: String?,
    hasOverlayPermission: Boolean,
    onRequestOverlayPermission: () -> Unit,
    onStartClick: () -> Unit,
    onStopClick: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenTest: () -> Unit,
    onOpenImageTest: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isRunningOrPaused = status != TapperStatus.IDLE

    var menuExpanded by remember { mutableStateOf(false) }
    var showAdd by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    var profileName by remember { mutableStateOf("") }
    var nameError by remember { mutableStateOf(false) }

    if (showAdd) {
        AlertDialog(onDismissRequest = { showAdd = false }, title = { Text("프로필 추가") },
            text = { OutlinedTextField(value = profileName, onValueChange = { profileName = it; nameError = false },
                label = { Text("프로필 이름") }, isError = nameError,
                supportingText = { if (nameError) Text("이름을 입력하거나 중복되지 않는 이름을 선택하세요.") }, singleLine = true) },
            confirmButton = { TextButton(onClick = { if (onAddProfile(profileName)) { showAdd = false } else { nameError = true } }) { Text("추가") } },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text("취소") } })
    }
    if (showDelete) {
        AlertDialog(onDismissRequest = { showDelete = false }, title = { Text("프로필 삭제") },
            text = { Text("${profileState.selected.name} 프로필을 삭제할까요?") },
            confirmButton = { TextButton(onClick = { onDeleteProfile(); showDelete = false }) { Text("삭제") } },
            dismissButton = { TextButton(onClick = { showDelete = false }) { Text("취소") } })
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(modifier = Modifier.weight(1f)) {
                OutlinedButton(onClick = { menuExpanded = true }, enabled = !isRunningOrPaused, modifier = Modifier.fillMaxWidth()) { Icon(painterResource(R.drawable.ic_person), contentDescription = null); Spacer(Modifier.width(8.dp)); Text(profileState.selected.name, maxLines = 1) }
                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    profileState.profiles.forEach { profile ->
                        DropdownMenuItem(text = { Text(profile.name) }, onClick = { onSelectProfile(profile.id); menuExpanded = false })
                    }
                }
            }
            OutlinedButton(onClick = { profileName = ""; nameError = false; showAdd = true }, enabled = !isRunningOrPaused) { Icon(painterResource(R.drawable.ic_add), contentDescription = null); Text("추가") }
            OutlinedButton(onClick = { showDelete = true }, enabled = !isRunningOrPaused && profileState.profiles.size > 1) { Icon(painterResource(R.drawable.ic_close), contentDescription = null); Text("삭제") }
        }
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "현재 상태: ${status.label}",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = "${config.count}개 지점 순환 · 간격: ${config.intervalMs}ms",
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }

        if (!hasOverlayPermission) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "다른 앱 위에 표시 권한이 필요합니다.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Button(onClick = onRequestOverlayPermission) {
                        Text("권한 허용하기")
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Button(
                onClick = onStartClick,
                enabled = !isRunningOrPaused && hasOverlayPermission,
                modifier = Modifier.weight(1f),
            ) {
                Icon(painterResource(R.drawable.ic_playarrow), contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("시작")
            }
            Button(
                onClick = onStopClick,
                enabled = isRunningOrPaused,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                ),
                modifier = Modifier.weight(1f),
            ) {
                Icon(painterResource(R.drawable.ic_close), contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("종료")
            }
        }

        OutlinedButton(
            onClick = onOpenSettings,
            enabled = !isRunningOrPaused,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(painterResource(R.drawable.ic_settings), contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("좌표 및 간격 설정")
        }

        OutlinedButton(onClick = onOpenTest, modifier = Modifier.fillMaxWidth()) {
            Icon(painterResource(R.drawable.ic_check), contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("터치 테스트 화면")
        }

        OutlinedButton(onClick = onOpenImageTest, modifier = Modifier.fillMaxWidth()) {
            Icon(painterResource(R.drawable.ic_check), contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("이미지 배경 테스트")
        }

        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "시작하면 일시중지 상태로 대기합니다. 플로팅 버튼을 눌러 재개하세요. 완전 종료는 이 화면의 종료 버튼으로 처리됩니다.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
