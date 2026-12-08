package com.example.ui.localization

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.LayoutDirection
import com.example.data.model.AppLanguageEntity
import com.example.data.model.TranslationEntryEntity
import java.util.Locale

data class LivoLanguageSpec(
  val code: String,
  val englishName: String,
  val nativeName: String,
  val isRtl: Boolean,
  val flagEmoji: String
)

class LivoStrings(
  val languageCode: String,
  val isRtl: Boolean,
  private val strings: Map<String, String>
) {
  val layoutDirection: LayoutDirection
    get() = if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

  fun tr(key: String, fallback: String? = null): String =
    strings[key] ?: fallback ?: LivoLanguageRegistry.defaultEnglish[key] ?: key

  operator fun get(key: String): String = tr(key)
}

val LocalLivoStrings = staticCompositionLocalOf {
  LivoStrings("en", false, LivoLanguageRegistry.defaultEnglish)
}

@Composable
fun livoStr(key: String, fallback: String? = null): String =
  LocalLivoStrings.current.tr(key, fallback)

object LivoLanguageRegistry {

  val supportedLanguages: List<LivoLanguageSpec> = listOf(
    LivoLanguageSpec("en", "English", "English", false, "🇺🇸"),
    LivoLanguageSpec("ur", "Urdu", "اردو", true, "🇵🇰"),
    LivoLanguageSpec("ar", "Arabic", "العربية", true, "🇸🇦"),
    LivoLanguageSpec("hi", "Hindi", "हिन्दी", false, "🇮🇳"),
    LivoLanguageSpec("tr", "Turkish", "Türkçe", false, "🇹🇷"),
    LivoLanguageSpec("id", "Indonesian", "Bahasa Indonesia", false, "🇮🇩"),
    LivoLanguageSpec("bn", "Bengali", "বাংলা", false, "🇧🇩"),
    LivoLanguageSpec("fa", "Persian", "فارسی", true, "🇮🇷"),
    LivoLanguageSpec("fr", "French", "Français", false, "🇫🇷"),
    LivoLanguageSpec("es", "Spanish", "Español", false, "🇪🇸"),
    LivoLanguageSpec("pt", "Portuguese", "Português", false, "🇧🇷"),
    LivoLanguageSpec("ru", "Russian", "Русский", false, "🇷🇺"),
    LivoLanguageSpec("zh", "Chinese", "中文", false, "🇨🇳"),
    LivoLanguageSpec("ja", "Japanese", "日本語", false, "🇯🇵"),
    LivoLanguageSpec("ko", "Korean", "한국어", false, "🇰🇷"),
    LivoLanguageSpec("de", "German", "Deutsch", false, "🇩🇪"),
    LivoLanguageSpec("th", "Thai", "ไทย", false, "🇹🇭"),
    LivoLanguageSpec("vi", "Vietnamese", "Tiếng Việt", false, "🇻🇳")
  )

  fun toSeedEntities(): List<AppLanguageEntity> =
    supportedLanguages.mapIndexed { index, spec ->
      AppLanguageEntity(
        languageCode = spec.code,
        englishName = spec.englishName,
        nativeName = spec.nativeName,
        isRtl = spec.isRtl,
        isEnabled = true,
        sortOrder = index + 1,
        completionPercent = 100
      )
    }

  fun detectDeviceLanguageCode(): String {
    val code = Locale.getDefault().language.lowercase()
    return if (supportedLanguages.any { it.code == code }) code else "en"
  }

  val defaultEnglish: Map<String, String> = linkedMapOf(
    "nav_home" to "Home",
    "nav_reel" to "Reels",
    "nav_chat" to "Chat",
    "nav_me" to "Me",
    "home_live_rooms" to "Live Voice Rooms",
    "home_create_room" to "Create Room",
    "home_refreshing" to "Refreshing rooms...",
    "home_no_rooms" to "No Live Rooms Available",
    "home_load_more" to "Load More Rooms",
    "home_ranking" to "Rankings",
    "home_categories" to "Top Categories",
    "room_mic_mute" to "Mute Mic",
    "room_mic_unmute" to "Unmute Mic",
    "room_speaker_mute" to "Mute Speaker",
    "room_speaker_unmute" to "Unmute Speaker",
    "room_minimize" to "Minimize",
    "room_leave" to "Leave Room",
    "room_return" to "Return to Room",
    "room_say_something" to "Say something...",
    "room_send" to "Send",
    "room_gifts" to "Gifts",
    "room_games" to "Games",
    "room_background_active" to "Voice room active in background",
    "profile_charm_level" to "Charm Level",
    "profile_wealth_level" to "Wealth Level",
    "profile_send_cp" to "Send CP Request",
    "profile_mention" to "@Mention",
    "profile_backpack" to "Backpack",
    "profile_wallet" to "Wallet",
    "profile_settings" to "Settings",
    "profile_themes" to "Themes & Appearance",
    "profile_language" to "Language",
    "profile_security" to "Account Security",
    "profile_manager_panel" to "Manager Panel",
    "cp_partner" to "Couple Partner",
    "cp_requests" to "CP Requests",
    "cp_accept" to "Accept",
    "cp_reject" to "Reject",
    "cp_end" to "End Relationship",
    "theme_title" to "Theme & Background",
    "theme_white_mode" to "White Mode",
    "theme_black_mode" to "Black Mode",
    "theme_custom_bg" to "Custom Background",
    "theme_store" to "Theme Store",
    "theme_apply" to "Apply Theme",
    "lang_title" to "Select Language",
    "lang_auto_detect" to "Device Auto-Detect",
    "auth_welcome" to "Welcome to Livo",
    "auth_google" to "Continue with Google",
    "auth_mobile" to "Mobile Login",
    "auth_whatsapp" to "WhatsApp OTP",
    "auth_gmail" to "Gmail Login",
    "auth_livo_id" to "Livo ID Login",
    "auth_sign_in" to "Sign In",
    "auth_sign_up" to "Create Account",
    "auth_forgot" to "Forgot Password?",
    "auth_logout_all" to "Logout All Devices",
    "save" to "Save",
    "cancel" to "Cancel",
    "delete" to "Delete",
    "upload" to "Upload",
    "loading" to "Loading..."
  )

  private val localizedDictionaries: Map<String, Map<String, String>> = mapOf(
    "ur" to mapOf(
      "nav_home" to "ہوم", "nav_reel" to "ریلز", "nav_chat" to "چیٹ", "nav_me" to "پروفائل",
      "home_live_rooms" to "لائیو وائس رومز", "home_create_room" to "روم بنائیں",
      "home_refreshing" to "رومز تازہ ہو رہے ہیں...", "home_no_rooms" to "کوئی لائیو روم دستیاب نہیں",
      "home_load_more" to "مزید رومز لوڈ کریں", "home_ranking" to "رینکنگز", "home_categories" to "زمرہ جات",
      "room_mic_mute" to "مائیک بند", "room_mic_unmute" to "مائیک آن",
      "room_speaker_mute" to "اسپیکر بند", "room_speaker_unmute" to "اسپیکر آن",
      "room_minimize" to "چھوٹا کریں", "room_leave" to "روم چھوڑیں", "room_return" to "روم میں واپس آئیں",
      "room_say_something" to "کچھ لکھیں...", "room_send" to "بھیجیں", "room_gifts" to "تحائف", "room_games" to "گیمز",
      "room_background_active" to "وائس روم پس منظر میں چل رہا ہے",
      "profile_charm_level" to "چارم لیول", "profile_wealth_level" to "ویلتھ لیول",
      "profile_send_cp" to "CP درخواست بھیجیں", "profile_mention" to "@مینشن",
      "profile_backpack" to "بیک پیک", "profile_wallet" to "والٹ", "profile_settings" to "ترتیبات",
      "profile_themes" to "تھیم اور بیک گراؤنڈ", "profile_language" to "زبان", "profile_security" to "اکاؤنٹ سیکیورٹی",
      "profile_manager_panel" to "مینیجر پینل",
      "cp_partner" to "کپل پارٹنر", "cp_requests" to "CP درخواستیں", "cp_accept" to "قبول کریں", "cp_reject" to "رد کریں", "cp_end" to "تعلق ختم کریں",
      "theme_title" to "تھیم اور بیک گراؤنڈ", "theme_white_mode" to "وائٹ موڈ", "theme_black_mode" to "بلیک موڈ", "theme_custom_bg" to "کسٹم بیک گراؤنڈ", "theme_store" to "تھیم اسٹور", "theme_apply" to "تھیم لاگو کریں",
      "lang_title" to "زبان منتخب کریں", "lang_auto_detect" to "ڈیوائس کی زبان",
      "auth_welcome" to "لیوو میں خوش آمدید", "auth_google" to "گوگل کے ساتھ جاری رکھیں", "auth_mobile" to "موبائل لاگ ان", "auth_whatsapp" to "واٹس ایپ OTP", "auth_gmail" to "جی میل لاگ ان", "auth_livo_id" to "لیوو آئی ڈی لاگ ان",
      "auth_sign_in" to "سائن ان", "auth_sign_up" to "نیا اکاؤنٹ", "auth_forgot" to "پاس ورڈ بھول گئے؟", "auth_logout_all" to "تمام ڈیوائسز سے لاگ آؤٹ",
      "save" to "محفوظ کریں", "cancel" to "منسوخ", "delete" to "حذف کریں", "upload" to "اپ لوڈ", "loading" to "لوڈ ہو رہا ہے..."
    ),
    "ar" to mapOf(
      "nav_home" to "الرئيسية", "nav_reel" to "ريلز", "nav_chat" to "الدردشة", "nav_me" to "حسابي",
      "home_live_rooms" to "غرف الصوت المباشرة", "home_create_room" to "إنشاء غرفة",
      "home_refreshing" to "جارٍ تحديث الغرف...", "home_no_rooms" to "لا توجد غرف نشطة",
      "home_load_more" to "عرض المزيد", "home_ranking" to "التصنيفات", "home_categories" to "التصنيفات",
      "room_mic_mute" to "كتم المايك", "room_mic_unmute" to "تشغيل المايك",
      "room_speaker_mute" to "كتم السماعة", "room_speaker_unmute" to "تشغيل السماعة",
      "room_minimize" to "تصغير", "room_leave" to "مغادرة الغرفة", "room_return" to "العودة للغرفة",
      "room_say_something" to "اكتب شيئاً...", "room_send" to "إرسال", "room_gifts" to "الهدايا", "room_games" to "الألعاب",
      "room_background_active" to "الغرفة الصوتية تعمل في الخلفية",
      "profile_charm_level" to "مستوى الجاذبية", "profile_wealth_level" to "مستوى الثروة",
      "profile_send_cp" to "إرسال طلب CP", "profile_mention" to "@إشارة",
      "profile_backpack" to "الحقيبة", "profile_wallet" to "المحفظة", "profile_settings" to "الإعدادات",
      "profile_themes" to "المظهر والخلفيات", "profile_language" to "اللغة", "profile_security" to "أمان الحساب",
      "profile_manager_panel" to "لوحة الإدارة",
      "cp_partner" to "شريك الثنائي", "cp_requests" to "طلبات CP", "cp_accept" to "قبول", "cp_reject" to "رفض", "cp_end" to "إنهاء العلاقة",
      "theme_title" to "المظهر والخلفية", "theme_white_mode" to "الوضع الأبيض", "theme_black_mode" to "الوضع الأسود", "theme_custom_bg" to "خلفية مخصصة", "theme_store" to "متجر الثيمات", "theme_apply" to "تطبيق المظهر",
      "lang_title" to "اختر اللغة", "lang_auto_detect" to "تلقائي حسب الجهاز",
      "auth_welcome" to "مرحباً بك في ليفو", "auth_google" to "المتابعة مع Google", "auth_mobile" to "دخول الجوال", "auth_whatsapp" to "رمز واتساب", "auth_gmail" to "دخول Gmail", "auth_livo_id" to "دخول معرف Livo",
      "auth_sign_in" to "تسجيل الدخول", "auth_sign_up" to "إنشاء حساب", "auth_forgot" to "نسيت كلمة المرور؟", "auth_logout_all" to "تسجيل الخروج من كل الأجهزة",
      "save" to "حفظ", "cancel" to "إلغاء", "delete" to "حذف", "upload" to "رفع", "loading" to "جارٍ التحميل..."
    ),
    "fa" to mapOf(
      "nav_home" to "خانه", "nav_reel" to "ریلز", "nav_chat" to "گفتگو", "nav_me" to "پروفایل",
      "home_live_rooms" to "اتاق‌های صوتی زنده", "home_create_room" to "ساخت اتاق",
      "home_no_rooms" to "اتاق فعالی وجود ندارد", "home_ranking" to "رتبه‌بندی",
      "room_mic_mute" to "قطع میکروفون", "room_mic_unmute" to "وصل میکروفون",
      "room_speaker_mute" to "قطع صدا", "room_speaker_unmute" to "وصل صدا",
      "room_leave" to "خروج از اتاق", "room_return" to "بازگشت به اتاق",
      "profile_charm_level" to "سطح جذابیت", "profile_wealth_level" to "سطح ثروت",
      "theme_white_mode" to "حالت سفید", "theme_black_mode" to "حالت سیاه", "theme_custom_bg" to "پس‌زمینه سفارشی",
      "lang_title" to "انتخاب زبان", "auth_welcome" to "به لیوو خوش آمدید",
      "save" to "ذخیره", "cancel" to "لغو"
    ),
    "hi" to mapOf(
      "nav_home" to "होम", "nav_reel" to "रील्स", "nav_chat" to "चैट", "nav_me" to "प्रोफ़ाइल",
      "home_live_rooms" to "लाइव वॉयस रूम", "home_create_room" to "रूम बनाएं",
      "home_no_rooms" to "कोई लाइव रूम उपलब्ध नहीं", "home_ranking" to "रैंकिंग",
      "room_mic_mute" to "माइक म्यूट", "room_mic_unmute" to "माइक चालू",
      "room_speaker_mute" to "स्पीकर म्यूट", "room_speaker_unmute" to "स्पीकर चालू",
      "room_leave" to "रूम छोड़ें", "room_return" to "रूम में वापस जाएं",
      "profile_charm_level" to "चार्म लेवल", "profile_wealth_level" to "वेल्थ लेवल",
      "theme_white_mode" to "व्हाइट मोड", "theme_black_mode" to "ब्लैक मोड", "theme_custom_bg" to "कस्टम बैकग्राउंड",
      "lang_title" to "भाषा चुनें", "auth_welcome" to "लिवो में आपका स्वागत है", "save" to "सहेजें", "cancel" to "रद्द करें"
    ),
    "tr" to mapOf(
      "nav_home" to "Ana Sayfa", "nav_reel" to "Reels", "nav_chat" to "Sohbet", "nav_me" to "Profil",
      "home_live_rooms" to "Canlı Ses Odaları", "home_create_room" to "Oda Kur",
      "room_mic_mute" to "Mikrofonu Kapat", "room_speaker_mute" to "Hoparlörü Kapat",
      "room_leave" to "Odadan Çık", "profile_charm_level" to "Cazibe Seviyesi", "profile_wealth_level" to "Zenginlik Seviyesi",
      "theme_white_mode" to "Beyaz Mod", "theme_black_mode" to "Siyah Mod", "lang_title" to "Dil Seçin", "save" to "Kaydet", "cancel" to "İptal"
    ),
    "id" to mapOf(
      "nav_home" to "Beranda", "nav_reel" to "Reels", "nav_chat" to "Obrolan", "nav_me" to "Saya",
      "home_live_rooms" to "Ruang Suara Langsung", "home_create_room" to "Buat Ruang",
      "room_mic_mute" to "Bisukan Mic", "room_speaker_mute" to "Bisukan Speaker", "room_leave" to "Keluar Ruang",
      "profile_charm_level" to "Level Pesona", "profile_wealth_level" to "Level Kekayaan",
      "theme_white_mode" to "Mode Putih", "theme_black_mode" to "Mode Hitam", "lang_title" to "Pilih Bahasa", "save" to "Simpan", "cancel" to "Batal"
    ),
    "bn" to mapOf(
      "nav_home" to "হোম", "nav_reel" to "রিলস", "nav_chat" to "চ্যাট", "nav_me" to "আমি",
      "home_live_rooms" to "লাইভ ভয়েস রুম", "home_create_room" to "রুম তৈরি করুন",
      "profile_charm_level" to "চার্ম লেভেল", "profile_wealth_level" to "ওয়েলথ লেভেল",
      "theme_white_mode" to "সাদা মোড", "theme_black_mode" to "কালো মোড", "lang_title" to "ভাষা নির্বাচন করুন", "save" to "সংরক্ষণ", "cancel" to "বাতিল"
    ),
    "fr" to mapOf(
      "nav_home" to "Accueil", "nav_reel" to "Reels", "nav_chat" to "Messages", "nav_me" to "Profil",
      "home_live_rooms" to "Salons vocaux en direct", "home_create_room" to "Créer un salon",
      "room_leave" to "Quitter", "profile_charm_level" to "Niveau Charme", "profile_wealth_level" to "Niveau Richesse",
      "theme_white_mode" to "Mode Blanc", "theme_black_mode" to "Mode Noir", "lang_title" to "Choisir la langue", "save" to "Enregistrer", "cancel" to "Annuler"
    ),
    "es" to mapOf(
      "nav_home" to "Inicio", "nav_reel" to "Reels", "nav_chat" to "Chat", "nav_me" to "Yo",
      "home_live_rooms" to "Salas de Voz en Vivo", "home_create_room" to "Crear Sala",
      "room_leave" to "Salir", "profile_charm_level" to "Nivel de Encanto", "profile_wealth_level" to "Nivel de Riqueza",
      "theme_white_mode" to "Modo Blanco", "theme_black_mode" to "Modo Negro", "lang_title" to "Seleccionar Idioma", "save" to "Guardar", "cancel" to "Cancelar"
    ),
    "pt" to mapOf(
      "nav_home" to "Início", "nav_reel" to "Reels", "nav_chat" to "Bate-papo", "nav_me" to "Eu",
      "home_live_rooms" to "Salas de Voz ao Vivo", "home_create_room" to "Criar Sala",
      "theme_white_mode" to "Modo Branco", "theme_black_mode" to "Modo Preto", "lang_title" to "Idioma", "save" to "Salvar", "cancel" to "Cancelar"
    ),
    "ru" to mapOf(
      "nav_home" to "Главная", "nav_reel" to "Рилс", "nav_chat" to "Чат", "nav_me" to "Профиль",
      "home_live_rooms" to "Голосовые комнаты", "home_create_room" to "Создать комнату",
      "theme_white_mode" to "Белый режим", "theme_black_mode" to "Чёрный режим", "lang_title" to "Выберите язык", "save" to "Сохранить", "cancel" to "Отмена"
    ),
    "zh" to mapOf(
      "nav_home" to "首页", "nav_reel" to "短视频", "nav_chat" to "聊天", "nav_me" to "我的",
      "home_live_rooms" to "语音聊天室", "home_create_room" to "创建房间",
      "profile_charm_level" to "魅力等级", "profile_wealth_level" to "财富等级",
      "theme_white_mode" to "浅色模式", "theme_black_mode" to "深黑模式", "lang_title" to "选择语言", "save" to "保存", "cancel" to "取消"
    ),
    "ja" to mapOf(
      "nav_home" to "ホーム", "nav_reel" to "リール", "nav_chat" to "チャット", "nav_me" to "マイ",
      "home_live_rooms" to "ボイスルーム", "home_create_room" to "ルーム作成",
      "theme_white_mode" to "ホワイトモード", "theme_black_mode" to "ブラックモード", "lang_title" to "言語を選択", "save" to "保存", "cancel" to "キャンセル"
    ),
    "ko" to mapOf(
      "nav_home" to "홈", "nav_reel" to "릴스", "nav_chat" to "채팅", "nav_me" to "내 정보",
      "home_live_rooms" to "라이브 보이스룸", "home_create_room" to "방 만들기",
      "theme_white_mode" to "화이트 모드", "theme_black_mode" to "블랙 모드", "lang_title" to "언어 선택", "save" to "저장", "cancel" to "취소"
    ),
    "de" to mapOf(
      "nav_home" to "Start", "nav_reel" to "Reels", "nav_chat" to "Chat", "nav_me" to "Profil",
      "home_live_rooms" to "Live-Sprachräume", "home_create_room" to "Raum erstellen",
      "theme_white_mode" to "Weißer Modus", "theme_black_mode" to "Schwarzer Modus", "lang_title" to "Sprache wählen", "save" to "Speichern", "cancel" to "Abbrechen"
    ),
    "th" to mapOf(
      "nav_home" to "หน้าหลัก", "nav_reel" to "รีล", "nav_chat" to "แชท", "nav_me" to "ฉัน",
      "home_live_rooms" to "ห้องเสียงสด", "home_create_room" to "สร้างห้อง",
      "theme_white_mode" to "โหมดขาว", "theme_black_mode" to "โหมดดำ", "lang_title" to "เลือกภาษา", "save" to "บันทึก", "cancel" to "ยกเลิก"
    ),
    "vi" to mapOf(
      "nav_home" to "Trang chủ", "nav_reel" to "Reels", "nav_chat" to "Trò chuyện", "nav_me" to "Tôi",
      "home_live_rooms" to "Phòng Thoại Trực Tiếp", "home_create_room" to "Tạo Phòng",
      "theme_white_mode" to "Chế độ Trắng", "theme_black_mode" to "Chế độ Đen", "lang_title" to "Chọn Ngôn ngữ", "save" to "Lưu", "cancel" to "Hủy"
    )
  )

  fun buildStrings(
    languageCode: String,
    customOverrides: List<TranslationEntryEntity>,
    languages: List<AppLanguageEntity>
  ): LivoStrings {
    val spec = languages.find { it.languageCode == languageCode }
    val isRtl = spec?.isRtl ?: supportedLanguages.find { it.code == languageCode }?.isRtl ?: false
    val merged = LinkedHashMap<String, String>(defaultEnglish)
    localizedDictionaries[languageCode]?.forEach { (k, v) -> merged[k] = v }
    customOverrides.filter { it.languageCode == languageCode }.forEach { entry ->
      if (entry.translatedText.isNotBlank()) merged[entry.stringKey] = entry.translatedText
    }
    return LivoStrings(languageCode = languageCode, isRtl = isRtl, strings = merged)
  }

  fun baseStringsFor(languageCode: String): Map<String, String> {
    val merged = LinkedHashMap<String, String>(defaultEnglish)
    localizedDictionaries[languageCode]?.forEach { (k, v) -> merged[k] = v }
    return merged
  }
}
