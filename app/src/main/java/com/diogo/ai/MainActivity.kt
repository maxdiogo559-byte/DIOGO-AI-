package com.diogo.ai

import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import org.json.JSONObject
import java.util.Locale

data class ChatMessage(val text: String, val fromUser: Boolean)

class MainActivity : ComponentActivity() {
    private var tts: TextToSpeech? = null
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this) { tts?.language = Locale("pt", "BR") }
        val prefs = getSharedPreferences("diogo", MODE_PRIVATE)
        setContent {
            var endpoint by remember { mutableStateOf(prefs.getString("endpoint", "https://api.openai.com/v1/chat/completions") ?: "") }
            var apiKey by remember { mutableStateOf(prefs.getString("key", "") ?: "") }
            var model by remember { mutableStateOf(prefs.getString("model", "gpt-4o-mini") ?: "") }
            var systemPrompt by remember { mutableStateOf(prefs.getString("prompt", "Você é a DIOGO AI, uma assistente útil e direta. Responda em português.") ?: "") }
            var showSettings by remember { mutableStateOf(false) }
            var input by remember { mutableStateOf("") }
            var busy by remember { mutableStateOf(false) }
            val messages = remember { mutableStateListOf<ChatMessage>() }
            val scope = rememberCoroutineScope()
            val speech = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
                val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
                if (!spoken.isNullOrBlank()) input = (input + " " + spoken).trim()
            }
            MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFF52D6FF), background = Color(0xFF080B14), surface = Color(0xFF121827))) {
                Surface(Modifier.fillMaxSize(), color = Color(0xFF080B14)) {
                    Column(Modifier.fillMaxSize().padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Column {
                                Text("DIOGO AI", style = MaterialTheme.typography.headlineSmall, color = Color.White)
                                Text("Sua inteligência artificial", color = Color(0xFF8EA2B8))
                            }
                            IconButton(onClick = { showSettings = true }) { Icon(Icons.Default.Settings, "Configurações", tint = Color.White) }
                        }
                        Spacer(Modifier.height(14.dp))
                        if (showSettings) {
                            Text("CONFIGURAÇÕES", color = Color(0xFF52D6FF))
                            OutlinedTextField(endpoint, { endpoint = it }, label = { Text("URL da API") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(apiKey, { apiKey = it }, label = { Text("Chave API") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(model, { model = it }, label = { Text("Modelo") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(systemPrompt, { systemPrompt = it }, label = { Text("Instruções da IA") }, modifier = Modifier.fillMaxWidth(), minLines = 3)
                            Button(onClick = {
                                prefs.edit().putString("endpoint", endpoint).putString("key", apiKey).putString("model", model).putString("prompt", systemPrompt).apply()
                                showSettings = false
                            }) { Text("Salvar configurações") }
                            TextButton(onClick = { showSettings = false }) { Text("Voltar ao chat") }
                        } else {
                            LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (messages.isEmpty()) item {
                                    Box(Modifier.fillMaxWidth().padding(top = 70.dp), contentAlignment = Alignment.Center) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text("Olá! Eu sou a DIOGO AI.", color = Color.White, style = MaterialTheme.typography.titleLarge)
                                            Text("Configure sua API e comece a conversar.", color = Color(0xFF8EA2B8))
                                        }
                                    }
                                }
                                items(messages) { msg ->
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (msg.fromUser) Arrangement.End else Arrangement.Start) {
                                        Surface(color = if (msg.fromUser) Color(0xFF123B55) else Color(0xFF182234), shape = RoundedCornerShape(16.dp)) {
                                            Column(Modifier.widthIn(max = 300.dp).padding(12.dp)) {
                                                Text(if (msg.fromUser) "VOCÊ" else "DIOGO AI", color = Color(0xFF52D6FF), style = MaterialTheme.typography.labelSmall)
                                                Text(msg.text, color = Color.White)
                                                if (!msg.fromUser) TextButton(onClick = { tts?.speak(msg.text, TextToSpeech.QUEUE_FLUSH, null, "reply") }) { Text("Ouvir resposta") }
                                            }
                                        }
                                    }
                                }
                            }
                            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                IconButton(onClick = {
                                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")
                                    }
                                    runCatching { speech.launch(intent) }
                                }) { Icon(Icons.Default.Mic, "Falar", tint = Color(0xFF52D6FF)) }
                                OutlinedTextField(input, { input = it }, modifier = Modifier.weight(1f), placeholder = { Text("Digite sua mensagem...") }, maxLines = 4)
                                IconButton(enabled = !busy && input.isNotBlank(), onClick = {
                                    val question = input.trim()
                                    input = ""
                                    messages.add(ChatMessage(question, true))
                                    busy = true
                                    scope.launch {
                                        val answer = withContext(Dispatchers.IO) { requestAnswer(endpoint, apiKey, model, systemPrompt, messages.toList()) }
                                        messages.add(ChatMessage(answer, false))
                                        busy = false
                                    }
                                }) { Icon(Icons.Default.Send, "Enviar", tint = Color(0xFF52D6FF)) }
                            }
                        }
                    }
                }
            }
        }
    }
    override fun onDestroy() { tts?.shutdown(); super.onDestroy() }
}

private fun requestAnswer(endpoint: String, key: String, model: String, system: String, history: List<ChatMessage>): String {
    if (endpoint.isBlank() || key.isBlank()) return "Abra as configurações e informe a URL da API e sua chave."
    return try {
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"; connectTimeout = 20000; readTimeout = 60000; doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Authorization", "Bearer $key")
        }
        val arr = org.json.JSONArray()
        arr.put(JSONObject().put("role", "system").put("content", system))
        history.forEach { arr.put(JSONObject().put("role", if (it.fromUser) "user" else "assistant").put("content", it.text)) }
        val body = JSONObject().put("model", model).put("messages", arr).toString()
        conn.outputStream.use { it.write(body.toByteArray(StandardCharsets.UTF_8)) }
        val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
        val response = stream.bufferedReader().use { it.readText() }
        if (conn.responseCode !in 200..299) "Erro da API (${conn.responseCode}): $response"
        else JSONObject(response).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content")
    } catch (e: Exception) { "Falha ao conectar: ${e.localizedMessage}" }
}
