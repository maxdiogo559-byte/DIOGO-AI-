package com.doping.ai

import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.graphics.BitmapFactory
import android.util.Base64
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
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

data class ChatMessage(val text: String, val fromUser: Boolean, val imageBase64: String? = null)

class MainActivity : ComponentActivity() {
    private var tts: TextToSpeech? = null
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        PDFBoxResourceLoader.init(applicationContext)
        tts = TextToSpeech(this) { tts?.language = Locale("pt", "BR") }
        val prefs = getSharedPreferences("doping", MODE_PRIVATE)
        setContent {
            val hordeEndpoint = "https://oai.aihorde.net/v1/chat/completions"
            val savedEndpoint = prefs.getString("endpoint", null).orEmpty()
            val savedModel = prefs.getString("model", null).orEmpty()
            val useHordeDefaults = savedEndpoint.isBlank() || savedEndpoint.contains("generativelanguage.googleapis.com") || savedEndpoint.contains("api.openai.com")
            var endpoint by remember { mutableStateOf(if (useHordeDefaults) hordeEndpoint else savedEndpoint) }
            var apiKey by remember { mutableStateOf(if (useHordeDefaults) "0000000000" else (prefs.getString("key", "") ?: "")) }
            val savedImageEndpoint = prefs.getString("image_endpoint", "").orEmpty()
            var imageEndpoint by remember { mutableStateOf(if (savedImageEndpoint.isBlank() || savedImageEndpoint.contains("api.openai.com")) "https://aihorde.net/api/v2/generate/async" else savedImageEndpoint) }
            var imageModel by remember { mutableStateOf(prefs.getString("image_model", "") ?: "") }
            var model by remember { mutableStateOf(if (useHordeDefaults || savedModel.isBlank() || savedModel.startsWith("gpt-") || savedModel.startsWith("gemini-")) "auto" else savedModel) }
            var systemPrompt by remember { mutableStateOf(prefs.getString("prompt", "Você é a DOPING AI, uma assistente útil e direta. Responda em português.") ?: "") }
            var showSettings by remember { mutableStateOf(false) }
            var input by remember { mutableStateOf("") }
            var busy by remember { mutableStateOf(false) }
            val messages = remember { mutableStateListOf<ChatMessage>() }
            val scope = rememberCoroutineScope()
            val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
                if (uri != null) {
                    busy = true
                    scope.launch {
                        val content = withContext(Dispatchers.IO) { readDocument(uri) }
                        if (content.startsWith("ERRO:")) messages.add(ChatMessage(content, false))
                        else {
                            messages.add(ChatMessage("Leia e analise este arquivo:\\n\\n" + content, true))
                            val answer = withContext(Dispatchers.IO) { requestAnswer(endpoint, apiKey, model, systemPrompt, messages.toList()) }
                            messages.add(ChatMessage(answer, false))
                        }
                        busy = false
                    }
                }
            }
            val speech = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
                val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
                if (!spoken.isNullOrBlank()) input = (input + " " + spoken).trim()
            }
            MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFF52D6FF), background = Color(0xFF080B14), surface = Color(0xFF121827))) {
                Surface(Modifier.fillMaxSize(), color = Color(0xFF080B14)) {
                    Column(Modifier.fillMaxSize().padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Column {
                                Text("DOPING AI", style = MaterialTheme.typography.headlineSmall, color = Color.White)
                                Text("Sua inteligência artificial", color = Color(0xFF8EA2B8))
                            }
                            IconButton(onClick = { showSettings = true }) { Icon(Icons.Default.Settings, "Configurações", tint = Color.White) }
                        }
                        Spacer(Modifier.height(14.dp))
                        if (showSettings) {
                            Text("CONFIGURAÇÕES", color = Color(0xFF52D6FF))
                            OutlinedTextField(endpoint, { endpoint = it }, label = { Text("URL da API") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(apiKey, { apiKey = it }, label = { Text("Chave anônima (não precisa criar)") }, modifier = Modifier.fillMaxWidth())
                            Text("Chat e imagens usam AI Horde gratuito, sem cartão ou chave pessoal. Imagens reais podem demorar conforme a fila de voluntários.", color = Color(0xFF8EA2B8), style = MaterialTheme.typography.bodySmall)
                            OutlinedTextField(imageEndpoint, { imageEndpoint = it }, label = { Text("URL da API de imagens") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(imageModel, { imageModel = it }, label = { Text("Modelo de imagens") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(model, { model = it }, label = { Text("Modelo") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(systemPrompt, { systemPrompt = it }, label = { Text("Instruções da IA") }, modifier = Modifier.fillMaxWidth(), minLines = 3)
                            Button(onClick = {
                                prefs.edit().putString("endpoint", endpoint).putString("key", apiKey).putString("model", model).putString("prompt", systemPrompt).putString("image_endpoint", imageEndpoint).putString("image_model", imageModel).apply()
                                showSettings = false
                            }) { Text("Salvar configurações") }
                            TextButton(onClick = { showSettings = false }) { Text("Voltar ao chat") }
                        } else {
                            LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (messages.isEmpty()) item {
                                    Box(Modifier.fillMaxWidth().padding(top = 70.dp), contentAlignment = Alignment.Center) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text("Olá! Eu sou a DOPING AI.", color = Color.White, style = MaterialTheme.typography.titleLarge)
                                            Text("Chat gratuito via AI Horde. Sem cartão ou cadastro.", color = Color(0xFF8EA2B8))
                                        }
                                    }
                                }
                                items(messages) { msg ->
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (msg.fromUser) Arrangement.End else Arrangement.Start) {
                                        Surface(color = if (msg.fromUser) Color(0xFF123B55) else Color(0xFF182234), shape = RoundedCornerShape(16.dp)) {
                                            Column(Modifier.widthIn(max = 300.dp).padding(12.dp)) {
                                                Text(if (msg.fromUser) "VOCÊ" else "DOPING AI", color = Color(0xFF52D6FF), style = MaterialTheme.typography.labelSmall)
                                                Text(msg.text, color = Color.White)
                                                msg.imageBase64?.let { encoded ->
                                                    val bytes = remember(encoded) { Base64.decode(encoded, Base64.DEFAULT) }
                                                    val bitmap = remember(encoded) { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }
                                                    bitmap?.let { Image(it, contentDescription = "Imagem gerada", modifier = Modifier.fillMaxWidth().heightIn(max = 300.dp)) }
                                                }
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
                                IconButton(enabled = !busy, onClick = { filePicker.launch(arrayOf("application/pdf", "text/plain")) }) { Icon(Icons.Default.AttachFile, "Ler PDF ou TXT", tint = Color(0xFF52D6FF)) }
                                OutlinedTextField(input, { input = it }, modifier = Modifier.weight(1f), placeholder = { Text("Mensagem ou descrição da imagem...") }, maxLines = 4)
                                IconButton(enabled = !busy && input.isNotBlank(), onClick = {
                                    val prompt = input.trim(); input = ""; messages.add(ChatMessage("Gerar imagem: " + prompt, true)); busy = true
                                    scope.launch {
                                        val result = withContext(Dispatchers.IO) { generateImage(imageEndpoint, apiKey, imageModel, prompt) }
                                        if (result.startsWith("ERRO:")) messages.add(ChatMessage(result, false)) else messages.add(ChatMessage("Imagem gerada.", false, result))
                                        busy = false
                                    }
                                }) { Icon(Icons.Default.Image, "Gerar imagem", tint = Color(0xFF52D6FF)) }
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
    private fun readDocument(uri: Uri): String {
        return try {
            val name = contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else "" } ?: ""
            val mime = contentResolver.getType(uri) ?: ""
            val stream = contentResolver.openInputStream(uri) ?: return "ERRO: Não consegui abrir o arquivo."
            stream.use {
                if (mime == "application/pdf" || name.endsWith(".pdf", true)) PDDocument.load(it).use { pdf -> PDFTextStripper().getText(pdf).take(25000) }
                else if (mime.startsWith("text/") || name.endsWith(".txt", true)) it.bufferedReader().use { reader -> reader.readText().take(25000) }
                else "ERRO: Formato não suportado. Escolha PDF ou TXT."
            }
        } catch (e: Exception) { "ERRO: Falha ao ler arquivo: " + e.localizedMessage }
    }
    override fun onDestroy() { tts?.shutdown(); super.onDestroy() }
}

private fun requestAnswer(endpoint: String, key: String, model: String, system: String, history: List<ChatMessage>): String {
    val cleanEndpoint = endpoint.trim().removeSuffix("/")
    val cleanKey = key.trim().ifBlank { "0000000000" }
    var cleanModel = model.trim()
    if (cleanEndpoint.isBlank()) return "Abra as configurações e informe a URL da API."
    if (!cleanEndpoint.startsWith("https://")) return "ERRO: A URL da API precisa começar com https://"
    return try {
        if (cleanEndpoint.contains("oai.aihorde.net")) {
            val modelsUrl = cleanEndpoint.substringBeforeLast("/chat/completions") + "/models"
            val modelsConn = (URL(modelsUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"; connectTimeout = 15000; readTimeout = 20000
                setRequestProperty("Authorization", "Bearer $cleanKey")
            }
            val modelsCode = modelsConn.responseCode
            val modelsBody = (if (modelsCode in 200..299) modelsConn.inputStream else modelsConn.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (modelsCode !in 200..299) return "AI Horde não conseguiu listar os modelos ($modelsCode): $modelsBody"
            val available = JSONObject(modelsBody).optJSONArray("data") ?: return "AI Horde não encontrou modelos disponíveis agora."
            if (available.length() == 0) return "Não há modelos online no AI Horde neste momento. Tente novamente mais tarde."
            if (cleanModel.isBlank() || cleanModel == "auto") {
                var bestId = available.getJSONObject(0).optString("id")
                var bestWorkers = -1
                var bestQueue = Int.MAX_VALUE
                for (i in 0 until available.length()) {
                    val item = available.getJSONObject(i)
                    val horde = item.optJSONObject("x_horde")
                    val workers = horde?.optInt("workers", 0) ?: 0
                    val queued = horde?.optInt("queued", Int.MAX_VALUE) ?: Int.MAX_VALUE
                    if (workers > bestWorkers || (workers == bestWorkers && queued < bestQueue)) {
                        bestId = item.optString("id")
                        bestWorkers = workers
                        bestQueue = queued
                    }
                }
                cleanModel = bestId
            }
        } else if (cleanKey.isBlank()) {
            return "Abra as configurações e informe sua chave API."
        }
        val conn = (URL(cleanEndpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"; connectTimeout = 20000; readTimeout = 180000; doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Authorization", "Bearer $cleanKey")
            setRequestProperty("X-Title", "DOPING AI")
        }
        val arr = org.json.JSONArray()
        arr.put(JSONObject().put("role", "system").put("content", system))
        history.forEach { arr.put(JSONObject().put("role", if (it.fromUser) "user" else "assistant").put("content", it.text)) }
        val body = JSONObject().put("model", cleanModel).put("messages", arr).toString()
        conn.outputStream.use { it.write(body.toByteArray(StandardCharsets.UTF_8)) }
        val code = conn.responseCode
        val response = (if (code in 200..299) conn.inputStream else conn.errorStream)
            ?.bufferedReader()?.use { it.readText() }.orEmpty()
        if (code !in 200..299) {
            val detail = try {
                val error = JSONObject(response).optJSONObject("error")
                error?.optString("message")?.takeIf { it.isNotBlank() }
                    ?: error?.optString("code")?.takeIf { it.isNotBlank() }
                    ?: response.takeIf { it.isNotBlank() }
            } catch (_: Exception) { response.takeIf { it.isNotBlank() } }
            "Erro da API ($code) em $cleanEndpoint. " +
                (detail ?: "O servidor não enviou detalhes. Confira se a URL está exatamente https://api.openai.com/v1/chat/completions e se a chave/modelo pertencem a um projeto com acesso à API.")
        } else {
            JSONObject(response).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content")
        }
    } catch (e: Exception) { "Falha ao conectar: ${e.localizedMessage}" }
}

private fun generateImage(endpoint: String, key: String, model: String, prompt: String): String {
    val base = endpoint.trim().removeSuffix("/")
    if (base.isBlank()) return "ERRO: URL de geração de imagens vazia."
    if (!base.startsWith("https://")) return "ERRO: A URL precisa começar com https://"
    val apiKey = key.trim().ifBlank { "0000000000" }
    return try {
        val headers = mapOf("apikey" to apiKey, "Client-Agent" to "DOPING-AI:1.0:android-app")
        val body = JSONObject().put("prompt", prompt)
            .put("params", JSONObject().put("width",512).put("height",512).put("steps",25).put("n",1).put("cfg_scale",7).put("sampler_name","k_euler").put("karras",true))
            .put("nsfw",false).put("censor_nsfw",true).put("r2",true)
        if (model.isNotBlank()) body.put("models", org.json.JSONArray().put(model.trim()))
        val submit = (URL(base).openConnection() as HttpURLConnection).apply {
            requestMethod="POST"; connectTimeout=30000; readTimeout=60000; doOutput=true
            setRequestProperty("Content-Type","application/json")
            headers.forEach { (name,value) -> setRequestProperty(name,value) }
        }
        submit.outputStream.use { it.write(body.toString().toByteArray(StandardCharsets.UTF_8)) }
        val submitCode=submit.responseCode
        val submitText=(if(submitCode in 200..299) submit.inputStream else submit.errorStream)?.bufferedReader()?.use{it.readText()}.orEmpty()
        if(submitCode !in 200..299) return "ERRO: AI Horde recusou o pedido ($submitCode): $submitText"
        val id=JSONObject(submitText).optString("id")
        if(id.isBlank()) return "ERRO: O serviço não retornou o identificador da imagem."
        val apiRoot=base.substringBeforeLast("/generate/async")
        var finished=false
        var waited=0
        while(waited<300) {
            Thread.sleep(3000); waited+=3
            val check=(URL("$apiRoot/generate/check/$id").openConnection() as HttpURLConnection).apply {
                requestMethod="GET"; connectTimeout=15000; readTimeout=20000
                headers.forEach{(name,value)->setRequestProperty(name,value)}
            }
            val code=check.responseCode
            val txt=(if(code in 200..299) check.inputStream else check.errorStream)?.bufferedReader()?.use{it.readText()}.orEmpty()
            if(code !in 200..299) return "ERRO: Não consegui verificar a geração ($code): $txt"
            val status=JSONObject(txt)
            if(status.optBoolean("faulted",false)) return "ERRO: Os trabalhadores não conseguiram gerar esta imagem. Tente novamente."
            if(status.optInt("finished",0)>0) { finished=true; break }
        }
        if(!finished) return "ERRO: A fila demorou mais de 5 minutos. Tente novamente mais tarde."
        val result=(URL("$apiRoot/generate/status/$id").openConnection() as HttpURLConnection).apply {
            requestMethod="GET"; connectTimeout=15000; readTimeout=30000
            headers.forEach{(name,value)->setRequestProperty(name,value)}
        }
        val resultCode=result.responseCode
        val resultText=(if(resultCode in 200..299) result.inputStream else result.errorStream)?.bufferedReader()?.use{it.readText()}.orEmpty()
        if(resultCode !in 200..299) return "ERRO: Falha ao obter a imagem ($resultCode): $resultText"
        val generations=JSONObject(resultText).optJSONArray("generations") ?: return "ERRO: O serviço terminou sem retornar imagem."
        if(generations.length()==0) return "ERRO: Nenhuma imagem foi gerada."
        val imageUrl=generations.getJSONObject(0).optString("img")
        if(imageUrl.isBlank()) return "ERRO: O serviço não retornou o endereço da imagem."
        val imageConn=(URL(imageUrl).openConnection() as HttpURLConnection).apply { requestMethod="GET"; connectTimeout=20000; readTimeout=60000 }
        if(imageConn.responseCode !in 200..299) return "ERRO: Não consegui baixar a imagem gerada."
        val bytes=imageConn.inputStream.use{it.readBytes()}
        if(bytes.isEmpty()) return "ERRO: A imagem recebida está vazia."
        Base64.encodeToString(bytes,Base64.NO_WRAP)
    } catch(e:Exception) { "ERRO: Falha ao gerar imagem: " + (e.localizedMessage ?: e.javaClass.simpleName) }
}
