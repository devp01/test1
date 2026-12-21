package com.example.ridervoice

/**
 * Rider taps a phrase (shown in their language); the app speaks it to the customer/merchant
 * in English or Arabic. Replace with cached cloud audio later for better voices and offline use.
 * NOTE: have native speakers review every string before real use.
 */
data class Phrase(
    val id: String,
    val en: String,
    val ar: String,
    val labels: Map<RiderLanguage, String>,
)

val PHRASES = listOf(
    Phrase("at_gate", "I'm at the gate.", "أنا عند البوابة.", mapOf(
        RiderLanguage.HINDI to "मैं गेट पर हूँ",
        RiderLanguage.URDU to "میں گیٹ پر ہوں",
        RiderLanguage.ARABIC to "أنا عند البوابة",
        RiderLanguage.MALAYALAM to "ഞാൻ ഗേറ്റിൽ ആണ്")),
    Phrase("come_down", "Please come down.", "من فضلك انزل.", mapOf(
        RiderLanguage.HINDI to "कृपया नीचे आइए",
        RiderLanguage.URDU to "براہ کرم نیچے آئیں",
        RiderLanguage.ARABIC to "من فضلك انزل",
        RiderLanguage.MALAYALAM to "ദയവായി താഴേക്ക് വരൂ")),
    Phrase("which_floor", "Which floor?", "أي طابق؟", mapOf(
        RiderLanguage.HINDI to "कौन सी मंज़िल?",
        RiderLanguage.URDU to "کون سی منزل؟",
        RiderLanguage.ARABIC to "أي طابق؟",
        RiderLanguage.MALAYALAM to "ഏത് നില?")),
    Phrase("share_location", "Please share your location.", "من فضلك شارك موقعك.", mapOf(
        RiderLanguage.HINDI to "कृपया अपनी लोकेशन भेजिए",
        RiderLanguage.URDU to "براہ کرم اپنی لوکیشن بھیجیں",
        RiderLanguage.ARABIC to "من فضلك شارك موقعك",
        RiderLanguage.MALAYALAM to "ദയവായി നിങ്ങളുടെ ലൊക്കേഷൻ അയയ്ക്കൂ")),
    Phrase("delay_5", "The order will be delayed by 5 minutes.", "سيتأخر الطلب خمس دقائق.", mapOf(
        RiderLanguage.HINDI to "ऑर्डर में 5 मिनट की देरी होगी",
        RiderLanguage.URDU to "آرڈر میں 5 منٹ کی تاخیر ہوگی",
        RiderLanguage.ARABIC to "سيتأخر الطلب خمس دقائق",
        RiderLanguage.MALAYALAM to "ഓർഡർ 5 മിനിറ്റ് വൈകും")),
    Phrase("cant_find", "I can't find the building.", "لا أستطيع إيجاد المبنى.", mapOf(
        RiderLanguage.HINDI to "मुझे बिल्डिंग नहीं मिल रही",
        RiderLanguage.URDU to "مجھے عمارت نہیں مل رہی",
        RiderLanguage.ARABIC to "لا أستطيع إيجاد المبنى",
        RiderLanguage.MALAYALAM to "എനിക്ക് കെട്ടിടം കണ്ടെത്താൻ കഴിയുന്നില്ല")),
)
