package top.maxims.couchdrums.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import top.maxims.couchdrums.core.Drum

object C {
    val back = Color(0xFF0F1016); val panel = Color(0xFF171923); val raised = Color(0xFF222532); val line = Color(0xFF2C3040)
    val text = Color(0xFFF3F1EC); val dim = Color(0xFF9A9EB0); val hot = Color(0xFFFF6B2C); val red = Color(0xFFFF3B4E)
}

/** Fonts are loaded differently on the phone and on the desktop, where the pictures for the store are made. */
object Fonts { var head: FontFamily = FontFamily.Default; var body: FontFamily = FontFamily.Default }

val Drum.tint get() = Color(color)

object S {
    var ru = true
    private fun t(r: String, e: String) = if (ru) r else e
    fun name(d: Drum) = when (d) {
        Drum.KickL -> t("Левая бочка", "Left kick"); Drum.KickR -> t("Правая бочка", "Right kick"); Drum.Snare -> t("Малый", "Snare")
        Drum.Tom -> t("Том", "Rack tom"); Drum.Floor -> t("Напольный том", "Floor tom"); Drum.Hat -> t("Хай-хэт", "Hi-hat")
        Drum.Ride -> t("Райд", "Ride"); Drum.Crash1 -> t("Крэш 1", "Crash 1"); Drum.Crash2 -> t("Крэш 2", "Crash 2")
    }
    fun short(d: Drum) = when (d) { Drum.KickL -> t("Бочка Л", "Kick L"); Drum.KickR -> t("Бочка П", "Kick R"); Drum.Floor -> t("Нап. том", "Floor"); Drum.Tom -> t("Том", "Tom"); else -> name(d) }
    val hits get() = t("удары", "hits"); val time get() = t("время", "time")
    val setup get() = t("Обучить", "Teach"); val takes get() = t("Дубли", "Takes"); val settings get() = t("Настройки", "Settings")
    val record get() = t("Записать", "Record"); val stop get() = t("Стоп", "Stop"); val back get() = t("Назад", "Back"); val done get() = t("Готово", "Done")
    val loading get() = t("Собираю установку…", "Setting up the kit…")
    val noHands get() = t("Наведи камеру на руки, чтобы кисти были крупно. Лицо и ноги не нужны", "Point the camera at your hands so they look big. Face and feet are not needed")
    fun hands(n: Int) = if (n == 0) t("рук не видно", "no hands") else if (n == 1) t("вижу руку", "one hand") else t("вижу обе руки", "both hands")
    val mic get() = t("звук", "sound"); val remove get() = t("Убрать", "Remove"); fun broken(s: String) = t("Камера не работает. ", "The camera failed. ") + s
    val kick get() = t("Бочка", "Kick drum"); val byHand get() = t("Рукой", "By hand"); val byFoot get() = t("Ногой", "By foot")
    val kickText get() = t("Чтобы играть бочку ногой, ступни должны быть в кадре.", "To play the kick with a foot, your feet must be in the picture.")
    val noHeadphones get() = t("В проводных наушниках удары слышно точнее", "Wired headphones make hits more accurate")
    val wireless get() = t("Bluetooth-наушники опаздывают, лучше проводные", "Bluetooth headphones lag, wired ones are better")
    val saved get() = t("Дубль сохранён", "Take saved"); val nothing get() = t("В дубле нет ударов", "No hits in this take")
    val welcome get() = t("Диван. Подушки.\nБарабаны.", "Couch. Pillows.\nDrums.")
    val welcomeText get() = t("Наведи камеру на руки, возьми палочки, линейки или что есть и бей по подушкам. Микрофон слышит удар, камера видит, куда он пришёлся, а играет настоящая метал-установка.",
        "Point the camera at your hands, grab sticks, rulers or anything and hit the pillows. The microphone hears each hit, the camera sees where it lands, and a real metal kit plays.")
    val privacy get() = t("Видео и звук остаются в телефоне. У приложения нет доступа в интернет.", "Video and sound stay on the phone. The app has no internet access.")
    val policy get() = t("Политика конфиденциальности", "Privacy policy")
    val allow get() = t("Включить камеру и микрофон", "Turn on camera and microphone")
    val teachTitle get() = t("Где что стоит", "Place your drums")
    val teachText get() = t("Выбери барабан и ударь 4 раза по его месту. Яркие уже на сцене, тусклые можно добавить.", "Pick a drum and hit its spot 4 times. Bright ones are on stage, dim ones can be added.")
    var feet = false
    fun teachNow(d: Drum) = if (d.foot && feet) t("Топни 4 раза: ${name(d).lowercase()}", "Stomp 4 times: ${name(d).lowercase()}") else t("Ударь 4 раза: ${name(d).lowercase()}", "Hit 4 times: ${name(d).lowercase()}")
    val reset get() = t("Сбросить", "Reset")
    val noTakes get() = t("Пока пусто. Нажми «Записать» на сцене и сыграй что-нибудь.", "Nothing here yet. Tap Record on the stage and play something.")
    fun takeHits(n: Int) = if (ru) "$n " + (if (n % 10 == 1 && n % 100 != 11) "удар" else if (n % 10 in 2..4 && n % 100 !in 12..14) "удара" else "ударов") else if (n == 1) "1 hit" else "$n hits"
    val play get() = t("Слушать", "Play"); val delete get() = t("Удалить", "Delete")
    val mode get() = t("Как играем", "How you play"); val couch get() = t("По дивану", "On the couch"); val air get() = t("В воздухе", "In the air")
    val couchText get() = t("Удар ловит микрофон. Самый быстрый и точный способ.", "The microphone catches the hit. Fastest and most accurate.")
    val airText get() = t("Удар ловит только камера. Беззвучно, но с небольшой задержкой.", "Only the camera catches the hit. Silent, with a small delay.")
    val with get() = t("Чем бьём", "What you hit with"); val sticks get() = t("Палочки", "Sticks"); val hands get() = t("Ладони", "Hands")
    val camera get() = t("Камера", "Camera"); val rear get() = t("Задняя", "Back"); val front get() = t("Передняя", "Front")
    val sens get() = t("Чувствительность к ударам", "Hit sensitivity"); val volume get() = t("Громкость", "Volume")
    val answer get() = t("Отклик", "Response"); val fast get() = t("Быстрее", "Faster"); val exact get() = t("Точнее", "More accurate")
    val credits get() = t("Звуки: MuldjordKit, Ларс Мульйорд, DrumGizmo.org, CC BY 4.0. Обработаны для приложения.", "Drum samples provided by DrumGizmo.org: MuldjordKit by Lars Muldjord, CC BY 4.0, processed for this app.")
}

private fun icon(d: String, line: Boolean = true) = ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
    .addPath(addPathNodes(d), fill = if (line) null else SolidColor(Color.White), stroke = if (line) SolidColor(Color.White) else null, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round).build()

object Icons {
    val target = icon("M12 3v4M12 17v4M3 12h4M17 12h4M12 9.5a2.5 2.5 0 1 0 0 5a2.5 2.5 0 1 0 0 -5")
    val list = icon("M4 7h11M4 12h11M4 17h7M18.5 17.5V8l2.5 1.5M18.5 17.5a1.8 1.8 0 1 1 -3.6 0a1.8 1.8 0 1 1 3.6 0")
    val sliders = icon("M4 8h8M18 8h2M4 16h2M12 16h8M15 5.5a2.5 2.5 0 1 0 0 5a2.5 2.5 0 1 0 0 -5M9 13.5a2.5 2.5 0 1 0 0 5a2.5 2.5 0 1 0 0 -5")
    val back = icon("M15 5l-7 7l7 7"); val play = icon("M8 5.5v13l10.5 -6.5z", false); val stop = icon("M7 7h10v10h-10z", false)
    val trash = icon("M5 7h14M10 7V4.5h4V7M7 7l1 12.5h8L17 7M10.5 11v5M13.5 11v5"); val check = icon("M5 12.5l4.5 4.5L19 7.5")
}

@Composable fun T(s: String, size: Int = 15, color: Color = C.text, weight: Int = 400, modifier: Modifier = Modifier, head: Boolean = false, lines: Int = Int.MAX_VALUE, center: Boolean = false) =
    Text(s, modifier, style = TextStyle(color = color, fontSize = size.sp, lineHeight = (size * if (head) 1.2f else 1.4f).sp, fontWeight = FontWeight(weight),
        fontFamily = if (head) Fonts.head else Fonts.body, textAlign = if (center) TextAlign.Center else TextAlign.Start), maxLines = lines, overflow = TextOverflow.Ellipsis)

@Composable fun Glyph(v: ImageVector, tint: Color = C.text, size: Dp = 22.dp) =
    Image(rememberVectorPainter(v), null, Modifier.size(size), colorFilter = ColorFilter.tint(tint))

@Composable fun Btn(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, fill: Color = C.raised, ink: Color = C.text, wide: Boolean = true) =
    Row(modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp)).background(fill).clickable(role = Role.Button, onClick = onClick).padding(horizontal = if (wide) 16.dp else 13.dp, vertical = 10.dp)
        .semantics { if (!wide) contentDescription = label },
        horizontalArrangement = Arrangement.spacedBy(9.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) Glyph(icon, ink)
        if (wide) T(label, 14, ink, 600, lines = 1)
    }

/** One of two. */
@Composable fun Pick(a: String, b: String, second: Boolean, set: (Boolean) -> Unit) =
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(C.raised).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        for ((i, s) in listOf(a, b).withIndex()) { val on = (i == 1) == second
            Box(Modifier.weight(1f).heightIn(min = 44.dp).clip(RoundedCornerShape(11.dp)).background(if (on) C.hot else Color.Transparent).selectable(on) { set(i == 1) }, Alignment.Center) {
                T(s, 14, if (on) Color(0xFF1B0B03) else C.text, 600, lines = 1) } }
    }

@Composable private fun Modifier.selectable(on: Boolean, f: () -> Unit) = clickable(role = Role.RadioButton, onClick = f).semantics { selected = on }
