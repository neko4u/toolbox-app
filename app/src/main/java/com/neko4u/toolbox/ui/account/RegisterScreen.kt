package com.neko4u.toolbox.ui.account

import androidx.compose.foundation.background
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
import androidx.compose.material3.Text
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

/** 注册页：调服务端 /api/toolbox/register/，校验规则与服务端一致（错误提示由服务端返回）。 */
@Composable
fun RegisterScreen(onBack: () -> Unit, onDone: () -> Unit) {
    val app = LocalContext.current.applicationContext as ToolboxApplication
    val sync = app.syncManager
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()

    var account by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var pwd by remember { mutableStateOf("") }
    var pwdConfirm by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    fun submit() {
        if (account.isBlank() || name.isBlank() || email.isBlank() || pwd.isBlank()) {
            toast.show("请填写账号、昵称、邮箱和密码", ToastType.ERROR)
            return
        }
        if (pwd != pwdConfirm) {
            toast.show("两次输入的密码不一致", ToastType.ERROR)
            return
        }
        scope.launch {
            busy = true
            try {
                sync.register(account.trim(), name.trim(), email.trim(), phone.trim(), pwd, pwdConfirm)
                toast.show("注册成功，正在登录…", ToastType.SUCCESS)
                sync.login(account.trim(), pwd)
                toast.show("已登录", ToastType.SUCCESS)
                onDone()
            } catch (e: ApiException) {
                toast.show(e.message ?: "注册失败，请稍后再试", ToastType.ERROR)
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
            IconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "返回",
                    tint = ToolboxColors.TextPrimary,
                )
            }
        }
        Text("注册", style = MaterialTheme.typography.headlineSmall, color = ToolboxColors.TextPrimary)
        Spacer(Modifier.height(4.dp))
        Text(
            text = "注册成功后自动登录，本地已有的备忘会上传到云端",
            style = MaterialTheme.typography.bodySmall,
            color = ToolboxColors.TextSecondary,
        )
        Spacer(Modifier.height(20.dp))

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
            value = name,
            onValueChange = { name = it },
            placeholder = { Text("昵称（4-16 位字母数字）", color = ToolboxColors.TextMuted) },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = ToolboxColors.TextPrimary),
            shape = RoundedCornerShape(10.dp),
            colors = authFieldColors(),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = email,
            onValueChange = { email = it },
            placeholder = { Text("邮箱", color = ToolboxColors.TextMuted) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = ToolboxColors.TextPrimary),
            shape = RoundedCornerShape(10.dp),
            colors = authFieldColors(),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = phone,
            onValueChange = { phone = it },
            placeholder = { Text("手机号（可选，最多 11 位）", color = ToolboxColors.TextMuted) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = ToolboxColors.TextPrimary),
            shape = RoundedCornerShape(10.dp),
            colors = authFieldColors(),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = pwd,
            onValueChange = { pwd = it },
            placeholder = { Text("密码（8-20 位，含大小写字母和数字）", color = ToolboxColors.TextMuted) },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = ToolboxColors.TextPrimary),
            shape = RoundedCornerShape(10.dp),
            colors = authFieldColors(),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = pwdConfirm,
            onValueChange = { pwdConfirm = it },
            placeholder = { Text("确认密码", color = ToolboxColors.TextMuted) },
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
                Text("  注册中…", fontSize = 15.sp)
            } else {
                Text("注册并登录", fontSize = 15.sp)
            }
        }
    }
}
