package com.example.jokes

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.jokes.data.Joke
import com.example.jokes.data.JokeRepository
import com.example.jokes.data.SharedPreferencesManager
import com.example.jokes.data.local.JokePageSource
import com.example.jokes.navigation.ScreenLifecycleLogger
import kotlinx.coroutines.launch

private const val JOKES_PER_PAGE = JokeRepository.PAGE_SIZE
private const val FALLBACK_MESSAGE =
    "Подборка заполнена локальными шутками. Нажмите «Обновить», чтобы загрузить из API."

@Composable
fun ContentScreen(
    jokeRepository: JokeRepository,
    onSettings: () -> Unit,
    onBack: () -> Unit
) {
    ScreenLifecycleLogger("ContentFragment")

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val preferences = remember { SharedPreferencesManager(context) }
    var pageNumber by remember { mutableIntStateOf(preferences.currentPage) }
    var isLoading by remember { mutableStateOf(true) }
    var isRefreshing by remember { mutableStateOf(false) }
    var offlineMessage by remember { mutableStateOf<String?>(null) }

    var menuExpanded by remember { mutableStateOf(false) }
    var newPageInput by remember { mutableStateOf("") }
    var createError by remember { mutableStateOf<String?>(null) }
    var isCreating by remember { mutableStateOf(false) }

    val jokesState = remember(pageNumber) { mutableStateOf<List<Joke>>(emptyList()) }
    val jokes = jokesState.value

    val pageSources by remember { jokeRepository.observePageSources() }
        .collectAsState(initial = emptyMap<Int, JokePageSource>())
    val pageNumbers = pageSources.keys.sorted()
    val pageSource = pageSources[pageNumber]

    fun selectPage(target: Int) {
        if (target == pageNumber) return
        isLoading = true
        offlineMessage = null
        pageNumber = target
        preferences.saveCurrentPage(target)
    }

    suspend fun loadInitial() {
        offlineMessage = null
        isLoading = true
        jokeRepository.loadInitialPage(pageNumber, JOKES_PER_PAGE)
            .onSuccess { source ->
                offlineMessage = when (source) {
                    JokePageSource.FALLBACK -> FALLBACK_MESSAGE
                    JokePageSource.API -> null
                }
            }
            .onFailure {
                offlineMessage = "Не удалось загрузить подборку №$pageNumber."
            }
        isLoading = false
    }

    suspend fun refresh() {
        isRefreshing = true
        createError = null
        jokeRepository.refreshPage(pageNumber, JOKES_PER_PAGE)
            .onSuccess { source ->
                offlineMessage = when (source) {
                    JokePageSource.FALLBACK -> FALLBACK_MESSAGE
                    JokePageSource.API -> null
                }
            }
            .onFailure {
                offlineMessage = "Не удалось обновить подборку. Показаны сохранённые шутки."
            }
        isRefreshing = false
    }

    suspend fun createPage() {
        val target = newPageInput.toIntOrNull()
        if (target == null) {
            createError = "Введите номер подборки"
            return
        }
        if (target <= 0) {
            createError = "Номер должен быть положительным"
            return
        }
        createError = null
        isCreating = true
        try {
            jokeRepository.createPage(target, JOKES_PER_PAGE)
                .onSuccess {
                    menuExpanded = false
                    newPageInput = ""
                    isLoading = true
                    pageNumber = target
                    preferences.saveCurrentPage(target)
                }
                .onFailure { error ->
                    createError = error.message ?: "Не удалось создать подборку"
                }
        } finally {
            isCreating = false
        }
    }

    LaunchedEffect(pageNumber) {
        launch {
            jokeRepository.observePage(pageNumber).collect { jokesState.value = it }
        }
        loadInitial()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 8.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilledTonalButton(
                onClick = onBack,
                modifier = Modifier.height(48.dp)
            ) {
                Icon(
                    Icons.Default.ArrowBack,
                    contentDescription = "Назад",
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text("Назад")
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Шутки",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "Подборка №$pageNumber • по $JOKES_PER_PAGE шутки",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            FilledTonalButton(
                onClick = onSettings,
                modifier = Modifier.size(48.dp),
                contentPadding = PaddingValues(0.dp)
            ) {
                Icon(
                    Icons.Default.Settings,
                    contentDescription = "Настройки",
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.weight(1f)) {
                OutlinedButton(
                    onClick = {
                        createError = null
                        menuExpanded = true
                    },
                    enabled = !isLoading && !isRefreshing && !isCreating,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Загрузить ещё")
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    if (pageNumbers.isEmpty()) {
                        DropdownMenuItem(
                            text = { Text("Подборок пока нет") },
                            onClick = {}
                        )
                    } else {
                        pageNumbers.forEach { number ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (number == pageNumber) "Подборка №$number (текущая)"
                                        else "Подборка №$number"
                                    )
                                },
                                enabled = !isCreating,
                                onClick = {
                                    menuExpanded = false
                                    selectPage(number)
                                }
                            )
                        }
                    }
                    HorizontalDivider()
                    Column(
                        modifier = Modifier
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .widthIn(min = 260.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = newPageInput,
                                onValueChange = { value ->
                                    if (value.all(Char::isDigit)) {
                                        newPageInput = value.take(6)
                                        createError = null
                                    }
                                },
                                label = { Text("Номер") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = { scope.launch { createPage() } },
                                enabled = newPageInput.isNotBlank() && !isCreating
                            ) {
                                Text(if (isCreating) "Создание..." else "Создать подборку")
                            }
                        }
                        createError?.let { error ->
                            Spacer(Modifier.height(4.dp))
                            Text(
                                error,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }

            Button(
                onClick = { scope.launch { refresh() } },
                enabled = !isLoading && !isRefreshing && !isCreating,
                modifier = Modifier.weight(1f)
            ) {
                Text(if (isRefreshing) "Обновление..." else "Обновить")
            }
        }

        if (pageSource == JokePageSource.FALLBACK) {
            Text(
                "Источник: локальные шутки",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }

        if (isLoading && jokes.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        } else if (jokes.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("Нет данных", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(8.dp))
                Text(
                    offlineMessage ?: "Проверьте подключение к интернету",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = { scope.launch { loadInitial() } },
                    enabled = !isLoading
                ) { Text("Повторить") }
            }
        } else {
            if (offlineMessage != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        offlineMessage.orEmpty(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    if (pageSource != JokePageSource.FALLBACK) {
                        TextButton(onClick = { scope.launch { refresh() } }) {
                            Text("Повторить")
                        }
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
            ) {
                items(jokes, key = { it.id }) { joke -> JokeCard(joke) }
                item {
                    Spacer(Modifier.height(88.dp))
                }
            }
        }
    }
}

@Composable
fun JokeCard(joke: Joke) {
    val container = when (joke.category) {
        "Программирование" -> MaterialTheme.colorScheme.primaryContainer
        "Работа" -> MaterialTheme.colorScheme.secondaryContainer
        "Животные" -> MaterialTheme.colorScheme.tertiaryContainer
        "Технологии" -> MaterialTheme.colorScheme.surfaceVariant
        else -> MaterialTheme.colorScheme.surface
    }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        colors = CardDefaults.cardColors(containerColor = container)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(joke.text, style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(joke.category, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (joke.rating > 0) {
                    Text("★ ${joke.rating}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
