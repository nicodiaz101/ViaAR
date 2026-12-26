package com.moovar.android.feature.departures

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.moovar.android.core.domain.model.DepartureMode
import com.moovar.android.feature.departures.components.AlertsBanner
import com.moovar.android.feature.departures.components.DepartureTicketCard
import com.moovar.android.feature.departures.components.StationInputField
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeparturesScreen(
    onNavigateBack: () -> Unit,
    onNavigateToSelector: (isOrigin: Boolean) -> Unit,
    onNavigateToAlerts: (lineId: String) -> Unit = {},
    onNavigateToJourney: (serviceId: String) -> Unit = {},
    onNavigateToMap: (lat: Double, lon: Double, title: String?) -> Unit = { _, _, _ -> },
    viewModel: DeparturesViewModel = hiltViewModel(),
    selectedOriginId: String? = null,
    selectedOriginName: String? = null,
    selectedDestId: String? = null,
    selectedDestName: String? = null
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    val argentinaZone = remember { ZoneId.of("America/Argentina/Buenos_Aires") }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    val effectiveScheduledDateTime = uiState.scheduledTime ?: remember(uiState.departureMode) {
        LocalDateTime.now(argentinaZone).withSecond(0).withNano(0)
    }
    val dateLabel = remember(effectiveScheduledDateTime) {
        val today = LocalDate.now(argentinaZone)
        val selectedDate = effectiveScheduledDateTime.toLocalDate()
        val shortFmt = DateTimeFormatter.ofPattern("dd/MM")
        when (selectedDate) {
            today -> "Hoy, ${selectedDate.format(shortFmt)}"
            today.plusDays(1) -> "Mañana, ${selectedDate.format(shortFmt)}"
            else -> selectedDate.format(DateTimeFormatter.ofPattern("EEE dd/MM/yyyy", Locale("es", "AR")))
        }
    }
    val timeLabel = remember(effectiveScheduledDateTime) {
        "${effectiveScheduledDateTime.format(DateTimeFormatter.ofPattern("HH:mm"))} hs"
    }

    LaunchedEffect(viewModel, lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            viewModel.events.collect { event ->
                when (event) {
                    is DeparturesUiEvent.NavigateToAlerts -> onNavigateToAlerts(event.lineId)
                    is DeparturesUiEvent.NavigateToJourney -> onNavigateToJourney(event.serviceId)
                    is DeparturesUiEvent.NavigateToMap -> onNavigateToMap(
                        event.coordinates.latitude,
                        event.coordinates.longitude,
                        event.title
                    )
                }
            }
        }
    }

    LaunchedEffect(selectedOriginId, selectedOriginName) {
        if (!selectedOriginId.isNullOrEmpty() && !selectedOriginName.isNullOrEmpty()) {
            viewModel.onOriginSelected(selectedOriginId, selectedOriginName)
        }
    }

    LaunchedEffect(selectedDestId, selectedDestName) {
        if (!selectedDestId.isNullOrEmpty() && !selectedDestName.isNullOrEmpty()) {
            viewModel.onDestinationSelected(selectedDestId, selectedDestName)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(uiState.line?.name ?: "Horarios") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Atrás")
                    }
                },
                actions = {
                    val hasOrigin = uiState.originStation != null
                    IconButton(
                        onClick = viewModel::onToggleFavorite,
                        enabled = hasOrigin
                    ) {
                        Icon(
                            imageVector = if (uiState.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = if (uiState.isFavorite) "Quitar de favoritos" else "Guardar en favoritos",
                            tint = if (uiState.isFavorite) {
                                MaterialTheme.colorScheme.primary
                            } else if (hasOrigin) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                            }
                        )
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (uiState.hasActiveAlerts) {
                AlertsBanner(onBannerClick = viewModel::onAlertsBannerClicked)
            }
            
            Column(modifier = Modifier.padding(16.dp)) {
                StationInputField(
                    value = uiState.originStation?.name ?: "",
                    label = "Origen",
                    isDestination = false,
                    onClick = { onNavigateToSelector(true) },
                    onClearClick = viewModel::onClearOrigin
                )
                Spacer(modifier = Modifier.height(8.dp))
                StationInputField(
                    value = uiState.destinationStation?.name ?: "",
                    label = "Destino",
                    isDestination = true,
                    onClick = { onNavigateToSelector(false) },
                    onClearClick = viewModel::onClearDestination,
                    onSwapClick = viewModel::onSwapStations
                )
            }
            
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 16.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clickable { viewModel.onDepartureModeSelected(DepartureMode.NOW) }
                        .padding(end = 16.dp)
                ) {
                    RadioButton(
                        selected = uiState.departureMode == DepartureMode.NOW,
                        onClick = { viewModel.onDepartureModeSelected(DepartureMode.NOW) }
                    )
                    Text("Salir ahora")
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { viewModel.onDepartureModeSelected(DepartureMode.SCHEDULED) }
                ) {
                    RadioButton(
                        selected = uiState.departureMode == DepartureMode.SCHEDULED,
                        onClick = { viewModel.onDepartureModeSelected(DepartureMode.SCHEDULED) }
                    )
                    Text("Programar")
                }
            }

            AnimatedVisibility(visible = uiState.departureMode == DepartureMode.SCHEDULED) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedCard(
                        onClick = { showDatePicker = true },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.CalendarToday,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "Fecha",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = dateLabel,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    OutlinedCard(
                        onClick = { showTimePicker = true },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Schedule,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "Hora",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = timeLabel,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            when {
                uiState.isLoadingDepartures -> {
                    androidx.compose.foundation.layout.Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        androidx.compose.material3.CircularProgressIndicator()
                    }
                }
                uiState.originStation == null -> {
                    androidx.compose.foundation.layout.Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (uiState.departureMode == DepartureMode.SCHEDULED) {
                                "Selecciona una estación de origen (y opcionalmente destino) para buscar servicios programados."
                            } else {
                                "Selecciona una estación de origen para consultar las próximas salidas."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                }
                uiState.error != null -> {
                    androidx.compose.foundation.layout.Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = uiState.error ?: "Error al cargar las próximas partidas.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                }
                uiState.departures.isEmpty() -> {
                    androidx.compose.foundation.layout.Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (uiState.departureMode == DepartureMode.SCHEDULED) {
                                "No se encontraron servicios programados para la fecha y hora seleccionadas."
                            } else {
                                "No se encontraron servicios próximos en este momento."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                }
                else -> {
                    val groupedDepartures = androidx.compose.runtime.remember(uiState.departures) {
                        uiState.departures.groupBy { it.direction }
                    }

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 16.dp)
                    ) {
                        groupedDepartures.forEach { (direction, departuresInGroup) ->
                            if (direction.isNotEmpty()) {
                                item(key = "header_$direction") {
                                    androidx.compose.material3.Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 6.dp),
                                        shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = androidx.compose.material.icons.Icons.AutoMirrored.Filled.ArrowForward,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = direction.uppercase(),
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                            items(departuresInGroup, key = { it.serviceId }) { departure ->
                                DepartureTicketCard(
                                    departure = departure,
                                    onCardClick = { viewModel.onTicketClicked(departure) },
                                    onMapClick = { viewModel.onMapButtonClicked(departure) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        val todayArgentina = LocalDate.now(argentinaZone)
        val initialDateMillis = effectiveScheduledDateTime.toLocalDate()
            .atStartOfDay(ZoneOffset.UTC)
            .toInstant()
            .toEpochMilli()
        val selectableDates = remember(todayArgentina) {
            object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                    val date = Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate()
                    return !date.isBefore(todayArgentina)
                }

                override fun isSelectableYear(year: Int): Boolean = year >= todayArgentina.year
            }
        }
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = initialDateMillis,
            selectableDates = selectableDates
        )

        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            val selectedLocalDate = Instant.ofEpochMilli(millis)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                            viewModel.onScheduledDateSelected(selectedLocalDate)
                        }
                        showDatePicker = false
                    }
                ) {
                    Text("Aceptar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancelar")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showTimePicker) {
        val timePickerState = rememberTimePickerState(
            initialHour = effectiveScheduledDateTime.hour,
            initialMinute = effectiveScheduledDateTime.minute,
            is24Hour = true
        )

        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("Seleccionar hora") },
            text = {
                androidx.compose.foundation.layout.Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    TimePicker(state = timePickerState)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.onScheduledTimeSelected(timePickerState.hour, timePickerState.minute)
                        showTimePicker = false
                    }
                ) {
                    Text("Aceptar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text("Cancelar")
                }
            }
        )
    }
}
