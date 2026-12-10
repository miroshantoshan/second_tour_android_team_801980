package ru.nto.guestmanagement.mobile.ui.list

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import ru.nto.guestmanagement.mobile.data.ApiResult
import ru.nto.guestmanagement.mobile.data.RequestStatus
import ru.nto.guestmanagement.mobile.data.RequestSummary
import ru.nto.guestmanagement.mobile.data.RequestsApi
import ru.nto.guestmanagement.mobile.data.formatDate
import ru.nto.guestmanagement.mobile.data.formatInterval
import ru.nto.guestmanagement.mobile.di.AppContainer
import ru.nto.guestmanagement.mobile.ui.TestIds
import ru.nto.guestmanagement.mobile.ui.common.StatusLabel
import ru.nto.guestmanagement.mobile.ui.common.containerViewModel
import ru.nto.guestmanagement.mobile.ui.refresh.RefreshGate
import ru.nto.guestmanagement.mobile.ui.refresh.ResumeEffect

private class RequestListModel(private val container: AppContainer) : ViewModel() {
    private val api = RequestsApi(container.httpClient)
    private val gate = RefreshGate()
    var filter by mutableStateOf<RequestStatus?>(null)
        private set
    var items by mutableStateOf<List<RequestSummary>?>(null)
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var offline by mutableStateOf(false)
        private set

    fun select(status: RequestStatus?, onSessionExpired: () -> Unit) {
        if (filter == status) return
        gate.cancel()
        filter = status
        items = null
        error = null
        offline = false
        refresh(onSessionExpired)
    }

    fun refresh(onSessionExpired: () -> Unit) {
        gate.launch(viewModelScope) {
            loading = true
            val code = container.session.current()
            if (code == null) {
                container.session.clear()
                onSessionExpired()
            } else {
                when (val result = api.list(code, filter)) {
                    is ApiResult.Success -> {
                        items = result.value
                        error = null
                        offline = false
                    }
                    ApiResult.Unauthorized -> {
                        container.session.clear()
                        onSessionExpired()
                    }
                    else -> {
                        if (items == null) error = "Не удалось загрузить заявки"
                        else offline = true
                    }
                }
            }
            loading = false
        }
    }

    fun logout(onLogout: () -> Unit) {
        gate.cancel()
        viewModelScope.launch {
            container.session.clear()
            onLogout()
        }
    }
}

@Composable
fun RequestListScreen(
    container: AppContainer,
    onOpenDetails: (Long) -> Unit,
    onAddRequest: () -> Unit,
    onLogout: () -> Unit,
    onSessionExpired: () -> Unit,
) {
    val model: RequestListModel = containerViewModel { RequestListModel(container) }
    ResumeEffect { model.refresh(onSessionExpired) }
    val filters = listOf(
        Triple("Все", null, TestIds.REQUESTS_FILTER_ALL),
        Triple("На рассмотрении", RequestStatus.PENDING, TestIds.REQUESTS_FILTER_PENDING),
        Triple("Одобрены", RequestStatus.APPROVED, TestIds.REQUESTS_FILTER_APPROVED),
        Triple("Отклонены", RequestStatus.REJECTED, TestIds.REQUESTS_FILTER_REJECTED),
        Triple("Отменены", RequestStatus.CANCELLED, TestIds.REQUESTS_FILTER_CANCELLED),
    )
    Column(modifier = Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Button(onClick = { model.refresh(onSessionExpired) }, modifier = Modifier.testTag(TestIds.REQUESTS_REFRESH)) {
                Text("Обновить")
            }
            Button(onClick = onAddRequest, modifier = Modifier.testTag(TestIds.REQUESTS_ADD)) {
                Text("Новая заявка")
            }
            Button(onClick = { model.logout(onLogout) }, modifier = Modifier.testTag(TestIds.REQUESTS_LOGOUT)) {
                Text("Выйти")
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            filters.forEach { (label, status, tag) ->
                FilterChip(
                    selected = model.filter == status,
                    onClick = { model.select(status, onSessionExpired) },
                    label = { Text(label) },
                    modifier = Modifier.testTag(tag),
                )
            }
        }
        if (model.error != null) Text(model.error!!, modifier = Modifier.testTag(TestIds.REQUESTS_ERROR))
        if (model.offline) Text("Нет связи", modifier = Modifier.testTag(TestIds.REQUESTS_OFFLINE))
        if (model.items?.isEmpty() == true && model.error == null) {
            Text("Заявок нет", modifier = Modifier.testTag(TestIds.REQUESTS_EMPTY))
        }
        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            itemsIndexed(model.items.orEmpty()) { index, item ->
                Card(
                    modifier = Modifier.fillMaxWidth()
                        .testTag(TestIds.requestsPos(index))
                        .pointerInput(item.id) { detectTapGestures { onOpenDetails(item.id) } }
                        .semantics { onClick { onOpenDetails(item.id); true } },
                ) {
                    Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(item.fullName, modifier = Modifier.testTag(TestIds.REQUEST_NAME))
                        Text(formatDate(item.validFrom), modifier = Modifier.testTag(TestIds.REQUEST_DATE))
                        Text(formatInterval(item.validFrom, item.validTo), modifier = Modifier.testTag(TestIds.REQUEST_TIME))
                        StatusLabel(item.status, TestIds.REQUEST_STATUS)
                    }
                }
            }
        }
    }
}
