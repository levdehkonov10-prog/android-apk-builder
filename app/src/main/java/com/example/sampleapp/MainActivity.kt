package com.example.sampleapp

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

data class Lesson(
    val id: Long = System.currentTimeMillis(),
    val number: Int,
    val name: String,
    val startMin: Int,
    val endMin: Int
) {
    fun startStr() = "%02d:%02d".format(startMin / 60, startMin % 60)
    fun endStr() = "%02d:%02d".format(endMin / 60, endMin % 60)
    fun timeRange() = "${startStr()} – ${endStr()}"
}

object Storage {
    fun saveDay(context: Context, dayOfWeek: Int, list: List<Lesson>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().apply {
                put("id", it.id)
                put("number", it.number)
                put("name", it.name)
                put("startMin", it.startMin)
                put("endMin", it.endMin)
            })
        }
        context.getSharedPreferences("sched_prefs", Context.MODE_PRIVATE)
            .edit().putString("day_$dayOfWeek", arr.toString()).apply()
        ScheduleWidget.updateAllWidgets(context)
    }

    fun loadDay(context: Context, dayOfWeek: Int): List<Lesson> {
        val raw = context.getSharedPreferences("sched_prefs", Context.MODE_PRIVATE)
            .getString("day_$dayOfWeek", null) ?: return emptyList()
        val arr = JSONArray(raw)
        return List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            Lesson(o.getLong("id"), o.getInt("number"), o.getString("name"), o.getInt("startMin"), o.getInt("endMin"))
        }
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ScheduleWidget.scheduleNextMinute(this)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(background = Color(0xFF0F1115), surface = Color(0xFF1A1D24))) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    ScheduleScreen()
                }
            }
        }
    }
}

@Composable
fun ScheduleScreen() {
    val context = LocalContext.current
    val days = listOf(2 to "Пн", 3 to "Вт", 4 to "Ср", 5 to "Чт", 6 to "Пт", 7 to "Сб")
    var selectedDay by remember {
        val today = Calendar.getInstance().get(Calendar.DAY_OF_WEEK)
        mutableStateOf(if (today in 2..7) today else 2)
    }
    var lessons by remember(selectedDay) { mutableStateOf(Storage.loadDay(context, selectedDay)) }
    var showDialog by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text("Моё расписание", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Color.White)
        Text("Виджет 4×2 обновляется автоматически", fontSize = 13.sp, color = Color.Gray)

        Spacer(Modifier.height(16.dp))

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(days) { (dayCode, title) ->
                val active = selectedDay == dayCode
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (active) Color(0xFF4DA6FF) else Color(0xFF1A1D24))
                        .clickable { selectedDay = dayCode }
                        .padding(horizontal = 18.dp, vertical = 10.dp)
                ) {
                    Text(title, color = if (active) Color.Black else Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(lessons.sortedBy { it.startMin }, key = { it.id }) { item ->
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1A1D24))
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${item.number} пара • ${item.timeRange()}", color = Color(0xFF4DA6FF), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text(item.name, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        }
                        TextButton(onClick = {
                            val updated = lessons.filterNot { it.id == item.id }
                            lessons = updated
                            Storage.saveDay(context, selectedDay, updated)
                        }) {
                            Text("Удалить", color = Color(0xFFFF6B6B))
                        }
                    }
                }
            }
        }

        Button(
            onClick = { showDialog = true },
            modifier = Modifier.fillMaxWidth().height(54.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4DA6FF))
        ) {
            Text("+ Добавить пару / урок", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
    }

    if (showDialog) {
        AddLessonDialog(
            nextNum = lessons.size + 1,
            onDismiss = { showDialog = false },
            onSave = { newLesson ->
                val updated = lessons + newLesson
                lessons = updated
                Storage.saveDay(context, selectedDay, updated)
                showDialog = false
            }
        )
    }
}

@Composable
fun AddLessonDialog(nextNum: Int, onDismiss: () -> Unit, onSave: (Lesson) -> Unit) {
    var num by remember { mutableStateOf(nextNum.toString()) }
    var name by remember { mutableStateOf("") }
    var start by remember { mutableStateOf("08:30") }
    var end by remember { mutableStateOf("10:00") }

    fun parseTime(str: String): Int? {
        val parts = str.trim().split(":")
        if (parts.size != 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        if (h !in 0..23 || m !in 0..59) return null
        return h * 60 + m
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Новая пара") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = num, onValueChange = { num = it }, label = { Text("Номер по счету") })
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Предмет (например, Математика)") })
                OutlinedTextField(value = start, onValueChange = { start = it }, label = { Text("Начало (ЧЧ:ММ)") })
                OutlinedTextField(value = end, onValueChange = { end = it }, label = { Text("Конец (ЧЧ:ММ)") })
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val s = parseTime(start)
                val e = parseTime(end)
                if (name.isNotBlank() && s != null && e != null && e > s) {
                    onSave(Lesson(number = num.toIntOrNull() ?: nextNum, name = name.trim(), startMin = s, endMin = e))
                }
            }) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}
