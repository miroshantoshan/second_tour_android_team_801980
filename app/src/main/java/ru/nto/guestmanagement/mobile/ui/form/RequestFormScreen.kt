package ru.nto.guestmanagement.mobile.ui.form

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import java.time.DateTimeException
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlinx.coroutines.launch
import ru.nto.guestmanagement.mobile.data.ApiResult
import ru.nto.guestmanagement.mobile.data.CreateRequestBody
import ru.nto.guestmanagement.mobile.data.RequestsApi
import ru.nto.guestmanagement.mobile.data.toApi
import ru.nto.guestmanagement.mobile.di.AppContainer
import ru.nto.guestmanagement.mobile.ui.TestIds

private data class FormValues(val name: String, val phone: String, val organization: String, val purpose: String, val date: String, val from: String, val to: String)

private fun date(value: String): LocalDate? {
    if (!Regex("[0-9]{2}\\.[0-9]{2}\\.[0-9]{4}").matches(value)) return null
    return try { LocalDate.of(value.substring(6, 10).toInt(), value.substring(3, 5).toInt(), value.substring(0, 2).toInt()) } catch (_: DateTimeException) { null }
}

private fun time(value: String): LocalTime? {
    if (!Regex("[0-9]{2}:[0-9]{2}").matches(value)) return null
    return try { LocalTime.of(value.substring(0, 2).toInt(), value.substring(3, 5).toInt()) } catch (_: DateTimeException) { null }
}

private fun validate(v: FormValues, now: LocalDateTime): Map<String, String> = buildMap {
    if (v.name.trim().length !in 5..150) put("fullName", "Введите ФИО от 5 до 150 символов")
    if (!Regex("\\+7[0-9]{10}").matches(v.phone.trim())) put("phone", "Введите телефон в формате +7 и 10 цифр")
    if (v.organization.trim().length > 150) put("organization", "Не более 150 символов")
    if (v.purpose.trim().length !in 5..200) put("purpose", "Введите цель от 5 до 200 символов")
    val day = date(v.date)
    val from = time(v.from)
    val to = time(v.to)
    if (day == null) put("date", "Введите существующую дату в формате ДД.ММ.ГГГГ")
    if (from == null) put("validFrom", "Введите время в формате ЧЧ:ММ")
    if (to == null) put("validTo", "Введите время в формате ЧЧ:ММ")
    if (day != null && from != null && LocalDateTime.of(day, from).isBefore(now)) put("validFrom", "Начало не может быть в прошлом")
    if (from != null && to != null && !to.isAfter(from)) put("validTo", "Окончание должно быть позже начала")
}

@Composable
private fun Field(label: String, value: String, change: (String) -> Unit, tag: String, error: String?, errorTag: String) {
    OutlinedTextField(value, change, label = { Text(label) }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag(tag))
    if (error != null) Text(error, modifier = Modifier.testTag(errorTag))
}

@Composable
fun RequestFormScreen(container: AppContainer, onBack: () -> Unit, onCreated: () -> Unit, onSessionExpired: () -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var phone by rememberSaveable { mutableStateOf("") }
    var organization by rememberSaveable { mutableStateOf("") }
    var purpose by rememberSaveable { mutableStateOf("") }
    var day by rememberSaveable { mutableStateOf("") }
    var from by rememberSaveable { mutableStateOf("") }
    var to by rememberSaveable { mutableStateOf("") }
    var attempted by rememberSaveable { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }
    var clientErrors by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var serverErrors by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var commonError by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val api = remember(container) { RequestsApi(container.httpClient) }
    fun values() = FormValues(name, phone, organization, purpose, day, from, to)
    fun changed(field: String) {
        serverErrors = serverErrors - field
        commonError = null
        if (attempted) clientErrors = validate(values(), container.timeProvider.now())
    }
    fun error(field: String) = serverErrors[field] ?: clientErrors[field]

    Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = onBack, modifier = Modifier.testTag(TestIds.FORM_BACK)) { Text("Назад") }
        Text("Новая заявка")
        Field("ФИО гостя", name, { name = it; changed("fullName") }, TestIds.FORM_FULL_NAME, error("fullName"), TestIds.FORM_ERROR_FULL_NAME)
        Field("Телефон", phone, { phone = it; changed("phone") }, TestIds.FORM_PHONE, error("phone"), TestIds.FORM_ERROR_PHONE)
        Field("Организация", organization, { organization = it; changed("organization") }, TestIds.FORM_ORGANIZATION, error("organization"), TestIds.FORM_ERROR_ORGANIZATION)
        Field("Цель посещения", purpose, { purpose = it; changed("purpose") }, TestIds.FORM_PURPOSE, error("purpose"), TestIds.FORM_ERROR_PURPOSE)
        Field("Дата (ДД.ММ.ГГГГ)", day, { day = it; changed("date") }, TestIds.FORM_DATE, error("date"), TestIds.FORM_ERROR_DATE)
        Field("Начало (ЧЧ:ММ)", from, { from = it; changed("validFrom") }, TestIds.FORM_TIME_FROM, error("validFrom"), TestIds.FORM_ERROR_VALID_FROM)
        Field("Окончание (ЧЧ:ММ)", to, { to = it; changed("validTo") }, TestIds.FORM_TIME_TO, error("validTo"), TestIds.FORM_ERROR_VALID_TO)
        if (commonError != null) Text(commonError!!, modifier = Modifier.testTag(TestIds.FORM_ERROR_COMMON))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = {
                if (sending) return@Button
                attempted = true
                val input = values()
                clientErrors = validate(input, container.timeProvider.now())
                commonError = null
                if (clientErrors.isNotEmpty()) return@Button
                val d = date(input.date)!!
                val body = CreateRequestBody(input.name.trim(), input.phone.trim(), input.organization.trim().ifEmpty { null }, input.purpose.trim(), LocalDateTime.of(d, time(input.from)!!).toApi(), LocalDateTime.of(d, time(input.to)!!).toApi())
                sending = true
                scope.launch {
                    try {
                        val code = container.session.current()
                        if (code == null) {
                            container.session.clear()
                            onSessionExpired()
                        } else when (val result = api.create(code, body)) {
                            is ApiResult.Success -> onCreated()
                            ApiResult.Unauthorized -> { container.session.clear(); onSessionExpired() }
                            is ApiResult.FieldErrors -> serverErrors = result.errors
                            is ApiResult.Conflict -> commonError = "На это время уже есть заявка для указанного телефона"
                            else -> commonError = "Не удалось отправить заявку. Попробуйте ещё раз"
                        }
                    } finally { sending = false }
                }
            }, enabled = !sending, modifier = Modifier.testTag(TestIds.FORM_SUBMIT)) { Text("Отправить") }
            if (sending) CircularProgressIndicator(modifier = Modifier.testTag(TestIds.FORM_LOADING))
        }
    }
}
