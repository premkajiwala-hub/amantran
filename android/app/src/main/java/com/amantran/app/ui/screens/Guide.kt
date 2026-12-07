package com.amantran.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amantran.app.model.Lang
import com.amantran.app.model.L10n
import com.amantran.app.model.Step
import com.amantran.app.model.label
import com.amantran.app.model.t
import com.amantran.app.ui.AppController
import com.amantran.app.ui.Overlay
import com.amantran.app.ui.components.Banner
import com.amantran.app.ui.components.PrimaryButton
import com.amantran.app.ui.components.Tone
import com.amantran.app.ui.theme.Palette

/** The Lotus app mark, drawn from the same shapes as the launcher icon. */
@Composable
fun LotusMark(size: Dp, modifier: Modifier = Modifier) {
    val petals = remember {
        listOf(
            "M50,70C38,66 22,58 20,42c10,-1 22,6 30,28Z" to listOf(Color(0xFFFF5C8A), Color(0xFFD9286A)),
            "M50,70C62,66 78,58 80,42c-10,-1 -22,6 -30,28Z" to listOf(Color(0xFFFF5C8A), Color(0xFFD9286A)),
            "M50,70C40,62 31,50 33,33c9,3 17,15 17,37Z" to listOf(Color(0xFFFF8A6B), Color(0xFFF2456E)),
            "M50,70C60,62 69,50 67,33c-9,3 -17,15 -17,37Z" to listOf(Color(0xFFFF8A6B), Color(0xFFF2456E)),
            "M50,70C43,58 41,42 50,25c9,17 7,33 0,45Z" to listOf(Color(0xFFFFC857), Color(0xFFFF8A3D)),
        ).map { (d, c) -> PathParser().parsePathString(d).toPath() to c }
    }
    Canvas(modifier.size(size)) {
        // The flower spans x 20..80, y 25..70 of a 100-unit box: centre and scale it.
        val s = this.size.width / 64f
        translate(left = -18f * s, top = -16f * s) {
            scale(s, s, pivot = Offset.Zero) {
                petals.forEach { (path, colors) ->
                    drawPath(path, Brush.verticalGradient(colors, startY = 25f, endY = 70f), alpha = 0.9f)
                }
            }
        }
    }
}

/** English / हिन्दी / ગુજરાતી switch for the app's own screens. */
@Composable
fun AppLanguagePicker(vm: AppController, modifier: Modifier = Modifier) {
    Row(
        modifier.clip(RoundedCornerShape(10.dp)).background(Color(0xFFE3E3E8)).padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Lang.entries.forEach { lang ->
            val on = L10n.lang == lang
            Box(
                Modifier
                    .weight(1f)
                    .height(34.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (on) Color.White else Color.Transparent)
                    .clickable { vm.setAppLanguage(lang) },
                contentAlignment = Alignment.Center,
            ) {
                Text(lang.native, style = MaterialTheme.typography.bodyMedium, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal)
            }
        }
    }
}

/** The top of a full-screen guide page: Close on the left, a title in the middle. */
@Composable
fun SheetHeader(title: String, onClose: () -> Unit, closeLabel: String = t("Close", "बंद करें", "બંધ કરો")) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = onClose) { Text(closeLabel, style = MaterialTheme.typography.bodyLarge) }
        Text(title, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.width(72.dp))
    }
}

@Composable
private fun Feature(icon: ImageVector, tint: Color, tile: Color, title: String, body: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(tile), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp))
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** First launch: what Amantran does, then how it works in four steps. */
@Composable
fun WelcomeScreen(vm: AppController) {
    var page by remember { mutableIntStateOf(0) }
    Column(
        Modifier.fillMaxSize().background(if (page == 0) Color.White else MaterialTheme.colorScheme.background)
            .statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 16.dp),
    ) {
        AppLanguagePicker(vm, Modifier.fillMaxWidth())
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 28.dp)) {
            if (page == 0) WelcomePage() else HowItWorksPage()
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (page == 0) {
                PrimaryButton(t("Get started", "शुरू करें", "શરૂ કરો"), onClick = { page = 1 })
                TextButton(onClick = { page = 1 }, modifier = Modifier.fillMaxWidth()) { Text(t("See how it works", "देखें कैसे काम करता है", "કેવી રીતે કામ કરે છે તે જુઓ")) }
            } else {
                PrimaryButton(t("Start with your card", "अपने कार्ड से शुरू करें", "તમારા કાર્ડથી શરૂ કરો"), onClick = vm::finishWelcome)
                TextButton(onClick = { vm.openOverlay(Overlay.GUIDE) }, modifier = Modifier.fillMaxWidth()) { Text(t("See what guests receive", "देखें मेहमानों को क्या मिलता है", "મહેમાનોને શું મળે છે તે જુઓ")) }
            }
        }
    }
}

@Composable
private fun ColumnScope.WelcomePage() {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(
            Modifier.size(108.dp).shadow(16.dp, RoundedCornerShape(27.dp), spotColor = Palette.Rose).clip(RoundedCornerShape(27.dp))
                .background(Brush.verticalGradient(listOf(Color.White, Color(0xFFEEEEF2)))),
            contentAlignment = Alignment.Center,
        ) { LotusMark(80.dp) }
        Text("Amantran", style = MaterialTheme.typography.headlineLarge.copy(fontSize = 34.sp))
        Text(
            t(
                "Send your invitation card to every guest on WhatsApp, each with their own name on it.",
                "अपना निमंत्रण कार्ड हर मेहमान को WhatsApp पर भेजें, हर कार्ड पर उनका अपना नाम।",
                "તમારું આમંત્રણ કાર્ડ દરેક મહેમાનને WhatsApp પર મોકલો, દરેક કાર્ડ પર તેમનું પોતાનું નામ.",
            ),
            style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
        )
    }
    Spacer(Modifier.height(36.dp))
    Column(verticalArrangement = Arrangement.spacedBy(22.dp)) {
        Feature(
            Icons.Filled.Create, Palette.Rose, Palette.RoseTint,
            t("Your own card", "आपका अपना कार्ड", "તમારું પોતાનું કાર્ડ"),
            t(
                "Use the card you already have. Place the name once; every guest gets theirs.",
                "जो कार्ड आपके पास है वही इस्तेमाल करें। नाम की जगह एक बार तय करें; हर मेहमान को अपना नाम मिलेगा।",
                "તમારી પાસે જે કાર્ડ છે તે જ વાપરો. નામની જગ્યા એક વાર નક્કી કરો; દરેક મહેમાનને પોતાનું નામ મળશે.",
            ),
        )
        Feature(
            Icons.Filled.Person, Color(0xFFE07A12), Color(0xFFFFF6E8),
            t("Guests from your contacts", "आपके कॉन्टैक्ट से मेहमान", "તમારા કોન્ટેક્ટમાંથી મહેમાનો"),
            t(
                "Names are tidied for the card. Contacts never leave your phone.",
                "कार्ड के लिए नाम ठीक किए जाते हैं। कॉन्टैक्ट आपके फ़ोन से बाहर नहीं जाते।",
                "કાર્ડ માટે નામ સુધારાય છે. કોન્ટેક્ટ તમારા ફોનની બહાર જતા નથી.",
            ),
        )
        Feature(
            Icons.AutoMirrored.Filled.Send, Palette.Green, Palette.GreenTint,
            t("One tap per guest", "हर मेहमान के लिए एक टैप", "દરેક મહેમાન માટે એક ટૅપ"),
            t(
                "WhatsApp opens their chat with the card and message ready. You press Send.",
                "WhatsApp में उनकी चैट कार्ड और संदेश के साथ खुलती है। भेजें आप दबाते हैं।",
                "WhatsApp માં તેમની ચેટ કાર્ડ અને સંદેશ સાથે ખૂલે છે. મોકલો તમે દબાવો છો.",
            ),
        )
    }
}

@Composable
private fun NumberedRow(n: Int, color: Color, title: String, body: String, onClick: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = if (body.isEmpty()) Alignment.CenterVertically else Alignment.Top,
    ) {
        Box(Modifier.size(30.dp).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
            Text("$n", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp))
            if (body.isNotEmpty()) Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (onClick != null) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Color(0xFFC7C7CC))
    }
}

@Composable
private fun ColumnScope.HowItWorksPage() {
    Text(t("HOW IT WORKS", "कैसे काम करता है", "કેવી રીતે કામ કરે છે"), style = MaterialTheme.typography.labelMedium, color = Palette.Rose)
    Spacer(Modifier.height(6.dp))
    Text(
        t("Four steps, about ten minutes", "चार चरण, लगभग दस मिनट", "ચાર પગલાં, લગભગ દસ મિનિટ"),
        style = MaterialTheme.typography.headlineMedium,
    )
    Text(
        t("Then one tap per guest. Everything stays on your phone.", "फिर हर मेहमान के लिए एक टैप। सब कुछ आपके फ़ोन में रहता है।", "પછી દરેક મહેમાન માટે એક ટૅપ. બધું તમારા ફોનમાં જ રહે છે."),
        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp),
    )
    Spacer(Modifier.height(20.dp))
    Column(Modifier.clip(RoundedCornerShape(18.dp)).background(Color.White)) {
        NumberedRow(1, Palette.Rose, t("Add your card", "कार्ड जोड़ें", "કાર્ડ ઉમેરો"),
            t("Choose the photo or PDF, then drag the sample name onto the blank line once.", "फ़ोटो या PDF चुनें, फिर नमूना नाम को खाली लाइन पर एक बार खींचें।", "ફોટો કે PDF પસંદ કરો, પછી નમૂનાનું નામ ખાલી લીટી પર એક વાર ખેંચો."))
        HorizontalDivider(Modifier.padding(start = 60.dp), color = Palette.Separator)
        NumberedRow(2, Palette.Rose, t("Pick your guests", "मेहमान चुनें", "મહેમાનો પસંદ કરો"),
            t("Tick them in your contacts. Names like \"Raj Office\" become \"Raj Shah\".", "कॉन्टैक्ट में उन्हें चुनें। \"Raj Office\" जैसे नाम \"Raj Shah\" बन जाते हैं।", "કોન્ટેક્ટમાં તેમને પસંદ કરો. \"Raj Office\" જેવા નામ \"Raj Shah\" બની જાય છે."))
        HorizontalDivider(Modifier.padding(start = 60.dp), color = Palette.Separator)
        NumberedRow(3, Palette.Rose, t("Write one message", "एक संदेश लिखें", "એક સંદેશ લખો"),
            t("In English, Hindi or Gujarati. {name} becomes each guest's own name.", "अंग्रेज़ी, हिन्दी या गुजराती में। {name} हर मेहमान का अपना नाम बन जाता है।", "અંગ્રેજી, હિન્દી કે ગુજરાતીમાં. {name} દરેક મહેમાનનું પોતાનું નામ બની જાય છે."))
        HorizontalDivider(Modifier.padding(start = 60.dp), color = Palette.Separator)
        NumberedRow(4, Palette.Rose, t("Send, one tap each", "भेजें, हर एक को एक टैप", "મોકલો, દરેકને એક ટૅપ"),
            t("WhatsApp opens the guest's chat with their card and message. You press Send there.", "WhatsApp में मेहमान की चैट उनके कार्ड और संदेश के साथ खुलती है। वहाँ आप भेजें दबाते हैं।", "WhatsApp માં મહેમાનની ચેટ તેમના કાર્ડ અને સંદેશ સાથે ખૂલે છે. ત્યાં તમે મોકલો દબાવો છો."))
    }
    Spacer(Modifier.height(14.dp))
    Banner(
        t(
            "Lost at any point? Tap the (i) button at the top for a picture guide of that step.",
            "कहीं अटक गए? उस चरण की चित्र-सहित गाइड के लिए ऊपर (i) बटन दबाएँ।",
            "ક્યાંય અટક્યા? તે પગલાની ચિત્ર સાથેની માર્ગદર્શિકા માટે ઉપર (i) બટન દબાવો.",
        ),
    )
}

/** A tiny drawing of a wedding card with the name box, used as the picture in help. */
@Composable
fun CardSketch(name: String, modifier: Modifier = Modifier, width: Dp = 140.dp) {
    Column(
        modifier.width(width).height(width * 1.36f).clip(RoundedCornerShape(6.dp)).background(Color(0xFFFFF6E6))
            .border(4.dp, Color(0xFF8B1E2D), RoundedCornerShape(6.dp)).padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically),
    ) {
        Text(t("Wedding Invitation", "शुभ विवाह", "શુભ લગ્ન"), color = Color(0xFF8B1E2D), fontSize = (width.value / 11).sp, fontWeight = FontWeight.SemiBold)
        Text(t("To,", "प्रति,", "પ્રતિ,"), color = Color(0xFF3D2A20), fontSize = (width.value / 18).sp)
        Box(Modifier.fillMaxWidth(0.85f).border(1.5.dp, Palette.Rose, RoundedCornerShape(3.dp)).padding(vertical = 2.dp), contentAlignment = Alignment.Center) {
            Text(name, color = Color(0xFF8B1E2D), fontSize = (width.value / 15).sp, maxLines = 1)
        }
        Text("Rita & Parth", color = Color(0xFF8B1E2D), fontSize = (width.value / 10).sp, fontWeight = FontWeight.SemiBold)
    }
}

private fun stepColor(step: Step): Color = when (step) {
    Step.CARD -> Palette.Rose
    Step.GUESTS -> Color(0xFFFF8A3D)
    Step.NAMES -> Color(0xFFE0A800)
    Step.LANGUAGES -> Color(0xFF8E5BD9)
    Step.MESSAGE -> Palette.Blue
    Step.REVIEW -> Color(0xFF13A8A8)
    Step.SEND -> Palette.Green
}

/** What to do on each step, in two sentences, for the Help page. */
private fun stepHelp(step: Step): String = when (step) {
    Step.CARD -> t(
        "Choose the photo or PDF of your card. Then drag the pink box onto the blank line; use Size and Width so your longest name fits.",
        "अपने कार्ड की फ़ोटो या PDF चुनें। फिर गुलाबी बॉक्स को खाली लाइन पर खींचें; आकार और चौड़ाई से सबसे लंबा नाम भी फ़िट करें।",
        "તમારા કાર્ડનો ફોટો કે PDF પસંદ કરો. પછી ગુલાબી બોક્સને ખાલી લીટી પર ખેંચો; કદ અને પહોળાઈ થી સૌથી લાંબું નામ પણ બેસાડો.",
    )
    Step.GUESTS -> t(
        "Tap Choose from contacts and tick your guests, or type or paste a list. Green WhatsApp means the number uses WhatsApp.",
        "\"कॉन्टैक्ट से चुनें\" पर टैप करके मेहमान चुनें, या सूची टाइप या पेस्ट करें। हरा WhatsApp मतलब नंबर WhatsApp पर है।",
        "\"કોન્ટેક્ટમાંથી પસંદ કરો\" પર ટૅપ કરીને મહેમાનો પસંદ કરો, અથવા યાદી ટાઇપ કે પેસ્ટ કરો. લીલું WhatsApp એટલે નંબર WhatsApp પર છે.",
    )
    Step.NAMES -> t(
        "Names were cleaned up for the card. Tap a guest to fix a name or number, or add Shri, bhai, ben or & Family with one tap.",
        "कार्ड के लिए नाम ठीक किए गए हैं। नाम या नंबर सुधारने के लिए मेहमान पर टैप करें, या एक टैप में श्री, भाई, बेन या & Family जोड़ें।",
        "કાર્ડ માટે નામ સુધારાયા છે. નામ કે નંબર સુધારવા મહેમાન પર ટૅપ કરો, અથવા એક ટૅપમાં શ્રી, ભાઈ, બેન કે & Family ઉમેરો.",
    )
    Step.LANGUAGES -> t(
        "Put each guest into English, Hindi or Gujarati. They get the message in that language, and their name on the card in its letters.",
        "हर मेहमान को English, हिन्दी या ગુજરાતી में रखें। उन्हें उसी भाषा में संदेश मिलेगा, और कार्ड पर नाम उसी लिपि में।",
        "દરેક મહેમાનને English, हिन्दी કે ગુજરાતીમાં મૂકો. તેમને એ જ ભાષામાં સંદેશ મળશે, અને કાર્ડ પર નામ એ જ લિપિમાં.",
    )
    Step.MESSAGE -> t(
        "Each language has its own tab. Write your message in one, then use Translate from in the others. Tap Guest's name, Date or Your own to put a tag where the cursor is.",
        "हर भाषा का अपना टैब है। एक में संदेश लिखें, फिर बाकी में \"इससे अनुवाद\" दबाएँ। कर्सर की जगह टैग डालने के लिए मेहमान का नाम, तारीख या अपना दबाएँ।",
        "દરેક ભાષાનું પોતાનું ટૅબ છે. એકમાં સંદેશ લખો, પછી બાકીમાં \"આમાંથી અનુવાદ\" દબાવો. કર્સરની જગ્યાએ ટૅગ ઉમેરવા મહેમાનનું નામ, તારીખ કે પોતાનું દબાવો.",
    )
    Step.REVIEW -> t(
        "See who gets which message, grouped by language. Tap a guest to see their exact card and message, then tap Start sending.",
        "देखें किसे कौन सा संदेश मिलेगा, भाषा के हिसाब से। किसी मेहमान पर टैप करके उनका कार्ड और संदेश देखें, फिर भेजना शुरू करें दबाएँ।",
        "જુઓ કોને કયો સંદેશ મળશે, ભાષા પ્રમાણે. કોઈ મહેમાન પર ટૅપ કરીને તેમનું કાર્ડ અને સંદેશ જુઓ, પછી મોકલવાનું શરૂ કરો દબાવો.",
    )
    Step.SEND -> t(
        "Tap Send Message on WhatsApp. Their chat opens with the card and message; press WhatsApp's Send, then Sent · next guest.",
        "\"WhatsApp पर संदेश भेजें\" दबाएँ। उनकी चैट कार्ड और संदेश के साथ खुलेगी; WhatsApp का भेजें दबाएँ, फिर भेजा · अगला मेहमान।",
        "\"WhatsApp પર સંદેશ મોકલો\" દબાવો. તેમની ચેટ કાર્ડ અને સંદેશ સાથે ખૂલશે; WhatsApp નું મોકલો દબાવો, પછી મોકલ્યું · આગળનો મહેમાન.",
    )
}

@Composable
private fun Faq(question: String, answer: String) {
    var open by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().clickable { open = !open }.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(question, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Icon(if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, null, tint = Color(0xFFC7C7CC))
        }
        if (open) Text(answer, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Opened from the (i) button: the current step first, then every step, questions and settings. */
@Composable
fun HelpScreen(vm: AppController, current: Step, onClose: () -> Unit) {
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding().navigationBarsPadding()) {
        SheetHeader(t("Help & guide", "मदद और गाइड", "મદદ અને માર્ગદર્શિકા"), onClose)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFFFFF0F5), Color(0xFFFFF6E8)))).padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (current == Step.SEND) PhoneSketch(width = 96.dp) else CardSketch(t("Guest's name", "मेहमान का नाम", "મહેમાનનું નામ"), width = 92.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        t("YOU'RE ON STEP ${current.ordinal + 1}", "आप चरण ${current.ordinal + 1} पर हैं", "તમે પગલું ${current.ordinal + 1} પર છો"),
                        style = MaterialTheme.typography.labelMedium, color = Palette.RoseDeep,
                    )
                    Text(current.label, style = MaterialTheme.typography.titleMedium)
                    Text(stepHelp(current), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Text(t("STEP BY STEP", "चरण दर चरण", "પગલે પગલું"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, top = 4.dp))
            Column(Modifier.clip(RoundedCornerShape(18.dp)).background(Color.White)) {
                Step.entries.forEachIndexed { i, s ->
                    if (i > 0) HorizontalDivider(Modifier.padding(start = 60.dp), color = Palette.Separator)
                    NumberedRow(s.ordinal + 1, stepColor(s), s.label, if (s == current) "" else stepHelp(s).substringBefore(". ") + ".") {
                        vm.goTo(s); onClose()
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White).clickable { vm.openOverlay(Overlay.GUIDE) }.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(Modifier.size(30.dp).clip(RoundedCornerShape(9.dp)).background(Palette.GreenTint), contentAlignment = Alignment.Center) {
                    Icon(Icons.AutoMirrored.Filled.Send, null, tint = Palette.Green, modifier = Modifier.size(17.dp))
                }
                Text(t("What happens in WhatsApp", "WhatsApp में क्या होता है", "WhatsApp માં શું થાય છે"), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Color(0xFFC7C7CC))
            }
            Text(t("COMMON QUESTIONS", "आम सवाल", "સામાન્ય પ્રશ્નો"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, top = 4.dp))
            Column(Modifier.clip(RoundedCornerShape(18.dp)).background(Color.White)) {
                Faq(
                    t("Does Amantran send on its own?", "क्या Amantran अपने-आप भेजता है?", "શું Amantran જાતે મોકલે છે?"),
                    t("No. WhatsApp opens with everything ready and you press Send yourself.", "नहीं। WhatsApp सब तैयार करके खुलता है और भेजें आप खुद दबाते हैं।", "ના. WhatsApp બધું તૈયાર કરીને ખૂલે છે અને મોકલો તમે જાતે દબાવો છો."),
                )
                HorizontalDivider(Modifier.padding(start = 16.dp), color = Palette.Separator)
                Faq(
                    t("The guest's chat didn't open", "मेहमान की चैट नहीं खुली", "મહેમાનની ચેટ ન ખૂલી"),
                    t(
                        "On the Send step, tap \"Pick the chat myself\" and choose the guest in WhatsApp. Check their number on the Names step.",
                        "भेजें चरण में \"चैट खुद चुनें\" दबाएँ और WhatsApp में मेहमान चुनें। नाम चरण में उनका नंबर जाँचें।",
                        "મોકલો પગલામાં \"ચેટ જાતે પસંદ કરો\" દબાવો અને WhatsApp માં મહેમાન પસંદ કરો. નામ પગલામાં તેમનો નંબર તપાસો.",
                    ),
                )
                HorizontalDivider(Modifier.padding(start = 16.dp), color = Palette.Separator)
                Faq(
                    t("Why do names show in English in my Gujarati message?", "मेरे हिन्दी संदेश में नाम अंग्रेज़ी में क्यों हैं?", "મારા ગુજરાતી સંદેશમાં નામ અંગ્રેજીમાં કેમ છે?"),
                    t(
                        "Tap \"Write names in ગુજરાતી\" on the Message step. You can fix any spelling by tapping the guest on the Names step.",
                        "संदेश चरण में \"नाम हिन्दी में लिखें\" दबाएँ। नाम चरण में मेहमान पर टैप करके वर्तनी सुधार सकते हैं।",
                        "સંદેશ પગલામાં \"નામ ગુજરાતીમાં લખો\" દબાવો. નામ પગલામાં મહેમાન પર ટૅપ કરીને જોડણી સુધારી શકો છો.",
                    ),
                )
                HorizontalDivider(Modifier.padding(start = 16.dp), color = Palette.Separator)
                Faq(
                    t("Are my contacts uploaded anywhere?", "क्या मेरे कॉन्टैक्ट कहीं अपलोड होते हैं?", "શું મારા કોન્ટેક્ટ ક્યાંય અપલોડ થાય છે?"),
                    t("No. Your contacts, guest list and cards stay on this phone.", "नहीं। आपके कॉन्टैक्ट, मेहमानों की सूची और कार्ड इसी फ़ोन में रहते हैं।", "ના. તમારા કોન્ટેક્ટ, મહેમાનોની યાદી અને કાર્ડ આ જ ફોનમાં રહે છે."),
                )
            }
            Column(Modifier.clip(RoundedCornerShape(18.dp)).background(Color.White)) {
                Row(Modifier.fillMaxWidth().clickable { vm.openOverlay(Overlay.WELCOME) }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(t("Replay the welcome tour", "स्वागत टूर फिर से देखें", "સ્વાગત ટૂર ફરીથી જુઓ"), Modifier.weight(1f), color = Palette.Rose, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                }
                HorizontalDivider(Modifier.padding(start = 16.dp), color = Palette.Separator)
                Row(Modifier.fillMaxWidth().clickable { vm.openOverlay(Overlay.SETTINGS) }.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Filled.Settings, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                    Text(t("Settings and language", "सेटिंग और भाषा", "સેટિંગ અને ભાષા"), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Color(0xFFC7C7CC))
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

/** A drawing of a phone with a guest's chat open, the card attached and the Amantran panel on top. */
@Composable
fun PhoneSketch(width: Dp = 236.dp, numbered: Boolean = false) {
    val k = width.value / 236f
    Box(Modifier.width(width).height(width * 1.7f)) {
        Column(
            Modifier.fillMaxSize().clip(RoundedCornerShape((34 * k).dp)).background(Color(0xFF1D1D1F)).padding((7 * k).dp)
                .clip(RoundedCornerShape((27 * k).dp)).background(Color(0xFF0B141A)),
        ) {
            Row(Modifier.fillMaxWidth().height((44 * k).dp).background(Color(0xFF1F2C33)).padding(horizontal = (10 * k).dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy((8 * k).dp)) {
                Box(Modifier.size((22 * k).dp).clip(CircleShape).background(Color(0xFF4A5A63)))
                Text("Nehaben Shah", color = Color(0xFFE9EDEF), fontSize = (12 * k).sp, fontWeight = FontWeight.SemiBold)
            }
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                CardSketch("Nehaben Shah", width = (128 * k).dp)
            }
            Row(Modifier.fillMaxWidth().padding((7 * k).dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy((6 * k).dp)) {
                Text(
                    t("Dear Nehaben, we warmly invite you…", "प्रिय नेहाबेन, आप सादर आमंत्रित हैं…", "પ્રિય નેહાબેન, આપને હાર્દિક આમંત્રણ…"),
                    Modifier.weight(1f).clip(RoundedCornerShape((14 * k).dp)).background(Color(0xFF1F2C33)).padding(horizontal = (9 * k).dp, vertical = (6 * k).dp),
                    color = Color(0xFFE9EDEF), fontSize = (9.5 * k).sp, maxLines = 2,
                )
                Box(Modifier.size((32 * k).dp).clip(CircleShape).background(Color(0xFF00A884)).border((2.5 * k).dp, Color(0xFFFFD60A), CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.AutoMirrored.Filled.Send, null, tint = Color.White, modifier = Modifier.size((15 * k).dp))
                }
            }
        }
        // The Amantran panel floating over the chat.
        Column(
            Modifier.padding(start = (14 * k).dp, end = (14 * k).dp, top = (54 * k).dp).fillMaxWidth()
                .clip(RoundedCornerShape((12 * k).dp)).background(Color(0xF2241B16)).padding((8 * k).dp),
            verticalArrangement = Arrangement.spacedBy((5 * k).dp),
        ) {
            Text("Amantran · 12 / 48", color = Color(0xFFF0E0D3), fontSize = (9 * k).sp)
            Box(Modifier.fillMaxWidth().height((22 * k).dp).clip(RoundedCornerShape(50)).background(Color(0xFF2E6B4F)).border((2 * k).dp, Color(0xFFFFD60A), RoundedCornerShape(50)), contentAlignment = Alignment.Center) {
                Text(t("✓ Sent · next guest", "✓ भेजा · अगला मेहमान", "✓ મોકલ્યું · આગળનો મહેમાન"), color = Color.White, fontSize = (10 * k).sp, fontWeight = FontWeight.SemiBold)
            }
        }
        if (numbered) {
            Marker(3, Modifier.offset(x = (-12).dp, y = (62 * k).dp))
            Marker(1, Modifier.offset(x = (-12).dp, y = (180 * k).dp))
            Marker(2, Modifier.align(Alignment.BottomEnd).offset(x = 12.dp, y = (-22 * k).dp))
        }
    }
}

@Composable
private fun Marker(n: Int, modifier: Modifier) {
    Box(modifier.size(24.dp).clip(CircleShape).background(Palette.Rose), contentAlignment = Alignment.Center) {
        Text("$n", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

/** What happens after tapping Send Message on WhatsApp, step by step with a picture. */
@Composable
fun WhatsAppGuideScreen(onClose: () -> Unit) {
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding().navigationBarsPadding()) {
        SheetHeader(t("Guide", "गाइड", "માર્ગદર્શિકા"), onClose)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(t("What happens in WhatsApp", "WhatsApp में क्या होता है", "WhatsApp માં શું થાય છે"), style = MaterialTheme.typography.headlineMedium)
            Text(
                t("Amantran never sends on its own. You see everything first.", "Amantran अपने-आप कभी नहीं भेजता। आप पहले सब कुछ देखते हैं।", "Amantran જાતે ક્યારેય મોકલતું નથી. તમે પહેલાં બધું જુઓ છો."),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { PhoneSketch(numbered = true) }
            Column(Modifier.clip(RoundedCornerShape(18.dp)).background(Color.White)) {
                NumberedRow(1, Palette.Rose, t("Their chat opens with their card and message ready.", "उनकी चैट उनके कार्ड और संदेश के साथ तैयार खुलती है।", "તેમની ચેટ તેમના કાર્ડ અને સંદેશ સાથે તૈયાર ખૂલે છે."), "")
                HorizontalDivider(Modifier.padding(start = 60.dp), color = Palette.Separator)
                NumberedRow(2, Palette.Rose, t("Tap WhatsApp's green Send arrow.", "WhatsApp का हरा भेजें तीर दबाएँ।", "WhatsApp નું લીલું મોકલો તીર દબાવો."), "")
                HorizontalDivider(Modifier.padding(start = 60.dp), color = Palette.Separator)
                NumberedRow(3, Palette.Rose, t("Tap \"Sent · next guest\" on the Amantran panel. The next chat opens.", "Amantran पैनल पर \"भेजा · अगला मेहमान\" दबाएँ। अगली चैट खुल जाएगी।", "Amantran પેનલ પર \"મોકલ્યું · આગળનો મહેમાન\" દબાવો. આગળની ચેટ ખૂલશે."), "")
            }
            Banner(
                t(
                    "The panel needs Android's \"Display over other apps\" permission once. Without it, Amantran asks \"Did it send?\" when you come back.",
                    "पैनल के लिए Android की \"Display over other apps\" अनुमति एक बार चाहिए। उसके बिना, वापस आने पर Amantran पूछेगा \"क्या भेजा गया?\"",
                    "પેનલ માટે Android ની \"Display over other apps\" પરવાનગી એક વાર જોઈએ. તેના વિના, પાછા આવો ત્યારે Amantran પૂછશે \"મોકલાયું?\"",
                ),
                tone = Tone.TIP,
            )
        }
        PrimaryButton(t("Got it", "समझ गया", "સમજાઈ ગયું"), onClick = onClose, modifier = Modifier.padding(16.dp))
    }
}
