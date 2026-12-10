package ru.nto.guestmanagement.mobile.ui.login

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import ru.nto.guestmanagement.mobile.data.ApiResult
import ru.nto.guestmanagement.mobile.data.RequestsApi
import ru.nto.guestmanagement.mobile.di.AppContainer
import ru.nto.guestmanagement.mobile.ui.TestIds

@Composable
fun LoginScreen(container: AppContainer, sessionExpired: Boolean, onLoggedIn: () -> Unit) {
    var code by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val api = remember(container) { RequestsApi(container.httpClient) }
    val valid = remember(code) { Regex("[A-Za-z0-9]{4}").matches(code) }

    LaunchedEffect(container) {
        if (container.session.current() != null) onLoggedIn()
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Вход")
        if (sessionExpired) Text("Сессия завершена", modifier = Modifier.testTag(TestIds.AUTH_SESSION_EXPIRED))
        OutlinedTextField(
            value = code,
            onValueChange = { code = it; error = null },
            label = { Text("Код сотрудника") },
            singleLine = true,
            modifier = Modifier.testTag(TestIds.AUTH_CODE),
        )
        if (error != null) Text(error!!, modifier = Modifier.testTag(TestIds.AUTH_ERROR))
        if (loading) CircularProgressIndicator(modifier = Modifier.testTag(TestIds.AUTH_LOADING))
        Button(
            onClick = {
                if (!valid || loading) return@Button
                val submittedCode = code
                loading = true
                error = null
                scope.launch {
                    when (val result = api.auth(submittedCode)) {
                        is ApiResult.Success -> {
                            container.session.save(submittedCode)
                            onLoggedIn()
                        }
                        else -> error = when (result) {
                            ApiResult.Unauthorized -> "Неверный код"
                            ApiResult.Network -> "Нет связи"
                            is ApiResult.Failure -> result.message ?: "Не удалось войти"
                            else -> "Не удалось войти"
                        }
                    }
                    loading = false
                }
            },
            enabled = valid && !loading,
            modifier = Modifier.testTag(TestIds.AUTH_SUBMIT),
        ) {
            Text("Войти")
        }
    }
}
