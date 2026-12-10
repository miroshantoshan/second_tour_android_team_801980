package ru.nto.guestmanagement.mobile.ui.details

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import ru.nto.guestmanagement.mobile.data.ApiResult
import ru.nto.guestmanagement.mobile.data.RequestDetails
import ru.nto.guestmanagement.mobile.data.RequestStatus
import ru.nto.guestmanagement.mobile.data.RequestsApi
import ru.nto.guestmanagement.mobile.data.formatDateTime
import ru.nto.guestmanagement.mobile.di.AppContainer
import ru.nto.guestmanagement.mobile.ui.TestIds
import ru.nto.guestmanagement.mobile.ui.common.StatusLabel
import ru.nto.guestmanagement.mobile.ui.common.containerViewModel
import ru.nto.guestmanagement.mobile.ui.refresh.RefreshGate
import ru.nto.guestmanagement.mobile.ui.refresh.ResumeEffect

private class DetailsModel(private val container: AppContainer, private val id: Long) : ViewModel() {
    private val api = RequestsApi(container.httpClient)
    private val gate = RefreshGate()
    var details by mutableStateOf<RequestDetails?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var offline by mutableStateOf(false)
        private set
    var cancelError by mutableStateOf<String?>(null)
        private set
    var cancelling by mutableStateOf(false)
        private set
    var confirm by mutableStateOf(false)
        private set

    fun showConfirm() { confirm = true }
    fun dismissConfirm() { confirm = false }

    fun refresh(onSessionExpired: () -> Unit) {
        gate.launch(viewModelScope) {
            val code = container.session.current()
            if (code == null) {
                container.session.clear()
                onSessionExpired()
            } else when (val result = api.get(code, id)) {
                is ApiResult.Success -> {
                    details = result.value
                    error = null
                    offline = false
                }
                ApiResult.Unauthorized -> {
                    container.session.clear()
                    onSessionExpired()
                }
                else -> {
                    if (details == null) error = "Не удалось загрузить заявку"
                    else offline = true
                }
            }
        }
    }

    fun cancel(onSessionExpired: () -> Unit) {
        if (cancelling) return
        confirm = false
        cancelling = true
        cancelError = null
        viewModelScope.launch {
            try {
                val code = container.session.current()
                if (code == null) {
                    container.session.clear()
                    onSessionExpired()
                } else when (val result = api.cancel(code, id)) {
                    is ApiResult.Success -> {
                        details = result.value
                        cancelError = null
                        offline = false
                    }
                    ApiResult.Unauthorized -> {
                        container.session.clear()
                        onSessionExpired()
                    }
                    is ApiResult.Conflict -> {
                        cancelError = "Заявка уже рассмотрена"
                        gate.cancel()
                        refresh(onSessionExpired)
                    }
                    else -> cancelError = "Не удалось отменить заявку. Попробуйте ещё раз"
                }
            } finally {
                cancelling = false
            }
        }
    }

    override fun onCleared() {
        gate.cancel()
        super.onCleared()
    }
}

@Composable
private fun DetailValue(label: String, value: String, tag: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("$label:")
        Text(value, modifier = Modifier.testTag(tag))
    }
}

@Composable
fun RequestDetailsScreen(container: AppContainer, requestId: Long, onBack: () -> Unit, onSessionExpired: () -> Unit) {
    val model: DetailsModel = containerViewModel { DetailsModel(container, requestId) }
    ResumeEffect { model.refresh(onSessionExpired) }
    BackHandler(enabled = !model.confirm, onBack = onBack)
    Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onBack, modifier = Modifier.testTag(TestIds.DETAILS_BACK)) { Text("Назад") }
            Button(onClick = { model.refresh(onSessionExpired) }, modifier = Modifier.testTag(TestIds.DETAILS_REFRESH)) { Text("Обновить") }
        }
        if (model.error != null) {
            Text(model.error!!, modifier = Modifier.testTag(TestIds.DETAILS_ERROR))
            Button(onClick = { model.refresh(onSessionExpired) }, modifier = Modifier.testTag(TestIds.DETAILS_RETRY)) { Text("Повторить") }
        }
        if (model.offline) Text("Нет связи", modifier = Modifier.testTag(TestIds.DETAILS_OFFLINE))
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            model.details?.let { d ->
                DetailValue("ID", d.id.toString(), TestIds.DETAILS_ID)
                DetailValue("ФИО", d.fullName, TestIds.DETAILS_NAME)
                DetailValue("Телефон", d.phone, TestIds.DETAILS_PHONE)
                if (!d.organization.isNullOrEmpty()) DetailValue("Организация", d.organization, TestIds.DETAILS_ORGANIZATION)
                DetailValue("Цель", d.purpose, TestIds.DETAILS_PURPOSE)
                DetailValue("Начало", formatDateTime(d.validFrom), TestIds.DETAILS_VALID_FROM)
                DetailValue("Окончание", formatDateTime(d.validTo), TestIds.DETAILS_VALID_TO)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Статус:")
                    StatusLabel(d.status, TestIds.DETAILS_STATUS)
                }
                DetailValue("Создана", formatDateTime(d.createdAt), TestIds.DETAILS_CREATED_AT)
                DetailValue("Изменена", formatDateTime(d.updatedAt), TestIds.DETAILS_UPDATED_AT)
                if (d.status == RequestStatus.REJECTED && d.comment != null) DetailValue("Комментарий", d.comment, TestIds.DETAILS_COMMENT)
            }
        }
        if (model.cancelError != null) Text(model.cancelError!!, modifier = Modifier.testTag(TestIds.DETAILS_CANCEL_ERROR))
        if (model.details?.status == RequestStatus.PENDING) {
            Button(onClick = model::showConfirm, enabled = !model.cancelling, modifier = Modifier.fillMaxWidth().testTag(TestIds.DETAILS_CANCEL)) { Text("Отменить заявку") }
        }
    }
    if (model.confirm) {
        AlertDialog(
            onDismissRequest = model::dismissConfirm,
            title = { Text("Отменить заявку?") },
            text = { Text("Подтвердите отмену заявки") },
            confirmButton = {
                Button(onClick = { model.cancel(onSessionExpired) }, modifier = Modifier.testTag(TestIds.DETAILS_CANCEL_CONFIRM)) { Text("Отменить заявку") }
            },
            dismissButton = {
                Button(onClick = model::dismissConfirm, modifier = Modifier.testTag(TestIds.DETAILS_CANCEL_DISMISS)) { Text("Назад") }
            },
        )
    }
}
