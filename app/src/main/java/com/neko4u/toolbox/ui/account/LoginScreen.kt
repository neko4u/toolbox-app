package com.neko4u.toolbox.ui.account

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neko4u.toolbox.ToolboxApplication
import com.neko4u.toolbox.data.remote.ApiException
import com.neko4u.toolbox.ui.components.LocalToast
import com.neko4u.toolbox.ui.components.ToastType
import com.neko4u.toolbox.ui.theme.ToolboxColors
import kotlinx.coroutines.launch

@Composable
fun authFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = ToolboxColors.Accent,
    unfocusedBorderColor = ToolboxColors.BorderSoft,
    focusedContainerColor = ToolboxColors.BgPrimary,
    unfocusedContainerColor = ToolboxColors.BgPrimary,
    cursorColor = ToolboxColors.Accent,
)

/** 登录页：复用服务端 /token_login/，成功后由「我的」页触发首次同步。 */
@Composable
fun LoginScreen(onBack: () -> Unit, onGoRegister: () -> Unit, onDone: () -> Unit) {
    val app = LocalContext.current.applicationContext as ToolboxApplication
    val sync = app.syncManager
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()

    var account by remember { mutableStateOf("") }
    var pwd by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    fun submit() {
        if (account.isBlank() || pwd.isBlank()) {
            toast.show("请填写账号和密码", ToastType.ERROR)
            return
        }
        scope.launch {
            busy = true
            try {
                sync.login(account.trim(), pwd)
                toast.show("登录成功", ToastType.SUCCESS)
                onDone()
            } catch (e: ApiException) {
                toast.show(e.message ?: "登录失败，请稍后再试", ToastType.ERROR)
            } finally {
                busy = false
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ToolboxColors.BgSecondary)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack, modifier = Modifier.padding(start = 0.dp)) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "返回",
                    tint = ToolboxColors.TextPrimary,
                )
            }
        }
        Text("登录", style = MaterialTheme.typography.headlineSmall, color = ToolboxColors.TextPrimary)
        Spacer(Modifier.height(4.dp))
        Text(
            text = "登录后备忘会保存在云端，本地与云端自动同步",
            style = MaterialTheme.typography.bodySmall,
            color = ToolboxColors.TextSecondary,
        )
        Spacer(Modifier.height(24.dp))

        OutlinedTextField(
            value = account,
            onValueChange = { account = it },
            placeholder = { Text("账号（4-20 位字母数字）", color = ToolboxColors.TextMuted) },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = ToolboxColors.TextPrimary),
            shape = RoundedCornerShape(10.dp),
            colors = authFieldColors(),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = pwd,
            onValueChange = { pwd = it },
            placeholder = { Text("密码", color = ToolboxColors.TextMuted) },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = ToolboxColors.TextPrimary),
            shape = RoundedCornerShape(10.dp),
            colors = authFieldColors(),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(22.dp))
        Button(
            onClick = { submit() },
            enabled = !busy,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = ToolboxColors.Accent,
                contentColor = Color.White,
            ),
        ) {
            if (busy) {
                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                Text("  登录中…", fontSize = 15.sp)
            } else {
                Text("登录", fontSize = 15.sp)
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("还没有账号？", style = MaterialTheme.typography.bodySmall, color = ToolboxColors.TextMuted)
            TextButton(onClick = onGoRegister) {
                Text("去注册", color = ToolboxColors.Accent, fontSize = 14.sp)
            }
        }
    }
}
