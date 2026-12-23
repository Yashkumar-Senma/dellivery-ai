package com.dellivery.agent;

/** Deterministic replies; only customer-confirmed values are interpolated. */
enum LocalizedReply {
    CLOSED(
        "This conversation is closed. Contact support if you need further help.",
        "यह बातचीत बंद हो गई है। अधिक सहायता के लिए सपोर्ट से संपर्क करें।",
        "Yeh chat band ho gayi hai. Aur madad ke liye support se contact karein.",
        "இந்த உரையாடல் முடிந்தது. மேலும் உதவி தேவைப்பட்டால் ஆதரவுக் குழுவைத் தொடர்புகொள்ளுங்கள்."),
    CLOSED_SHORT(
        "This conversation is closed.",
        "यह बातचीत बंद हो गई है।",
        "Yeh chat band ho gayi hai.",
        "இந்த உரையாடல் முடிந்தது."),
    PROCESSED(
        "The re-attempt request has already been processed.",
        "दोबारा डिलीवरी का अनुरोध पहले ही पूरा किया जा चुका है।",
        "Dobara delivery ki request pehle hi process ho chuki hai.",
        "மீண்டும் டெலிவரி செய்வதற்கான கோரிக்கை ஏற்கெனவே செயல்படுத்தப்பட்டது."),
    ABUSE(
        "I will end this conversation now. Please contact support if you need further help.",
        "मैं अब यह बातचीत बंद कर रहा हूँ। अधिक सहायता के लिए सपोर्ट से संपर्क करें।",
        "Main ab yeh chat band kar raha hoon. Madad ke liye support se contact karein.",
        "இந்த உரையாடலை இப்போது முடிக்கிறேன். மேலும் உதவி தேவைப்பட்டால் ஆதரவுக் குழுவைத் தொடர்புகொள்ளுங்கள்."),
    NO_CHANGE(
        "No change was made. How can I help with your delivery?",
        "कोई बदलाव नहीं हुआ। डिलीवरी में कैसे मदद करूँ?",
        "Koi change nahi hua. Delivery mein kaise madad karun?",
        "எந்த மாற்றமும் செய்யப்படவில்லை. டெலிவரிக்கு எப்படி உதவலாம்?"),
    NO_SLOT_CHANGE(
        "No change was made. Tell me if you would like to try a different date or slot.",
        "कोई बदलाव नहीं हुआ। दूसरी तारीख या समय चाहिए तो बताइए।",
        "Koi change nahi hua. Dusri date ya slot chahiye toh bataiye.",
        "எந்த மாற்றமும் செய்யப்படவில்லை. வேறு தேதி அல்லது நேரம் வேண்டுமா?"),
    OFFER_REATTEMPT(
        "I can help arrange another delivery attempt. Would you like to schedule one?",
        "मैं दोबारा डिलीवरी की व्यवस्था कर सकता हूँ। क्या आप तारीख और समय चुनना चाहेंगे?",
        "Main dobara delivery arrange kar sakta hoon. Kya aap date aur slot chunna chahenge?",
        "மீண்டும் டெலிவரி செய்ய ஏற்பாடு செய்யலாம். தேதி மற்றும் நேரத்தைத் தேர்வு செய்ய விரும்புகிறீர்களா?"),
    INVALID_DATE(
        "Please choose a delivery date from today through the next 3 days, excluding Sundays.",
        "कृपया आज से अगले 3 दिनों के भीतर की तारीख चुनें, रविवार छोड़कर।",
        "Aaj se agle 3 din ke andar date chuniye, Sunday chhodkar.",
        "இன்று முதல் அடுத்த 3 நாட்களுக்குள் ஒரு தேதியைத் தேர்வு செய்யுங்கள்; ஞாயிறு தவிர."),
    ASK_DATE(
        "What date would work for another delivery attempt? Please choose within the next 3 days, excluding Sundays.",
        "दोबारा डिलीवरी के लिए कौन सी तारीख ठीक रहेगी? अगले 3 दिनों के भीतर चुनें, रविवार छोड़कर।",
        "Dobara delivery ke liye kaunsi date theek rahegi? Agle 3 din ke andar chuniye, Sunday chhodkar.",
        "மீண்டும் டெலிவரி செய்ய எந்த தேதி வசதியாக இருக்கும்? அடுத்த 3 நாட்களுக்குள் தேர்வு செய்யுங்கள்; ஞாயிறு தவிர."),
    ASK_SLOT(
        "Which delivery slot do you prefer: morning, afternoon, or evening?",
        "डिलीवरी के लिए कौन सा समय चाहिए: सुबह, दोपहर या शाम?",
        "Kaunsa delivery slot chahiye: subah, dopahar ya shaam?",
        "எந்த நேரம் வசதியாக இருக்கும்: காலை, மதியம் அல்லது மாலை?"),
    OPEN_ADDRESS(
        "Hello! There was an address issue with your delivery. %s",
        "नमस्ते! आपकी डिलीवरी के पते में समस्या थी। %s",
        "Namaste! Aapki delivery ke address mein dikkat thi. %s",
        "வணக்கம்! உங்கள் டெலிவரி முகவரியில் சிக்கல் இருந்தது. %s"),
    OPEN_REFUSAL(
        "Hello! The delivery was not accepted. Do you still want the parcel, or would you like to return it?",
        "नमस्ते! डिलीवरी स्वीकार नहीं हुई। क्या आपको पार्सल अभी भी चाहिए या वापस भेजना है?",
        "Namaste! Delivery accept nahi hui. Aapko parcel abhi bhi chahiye ya wapas bhejna hai?",
        "வணக்கம்! டெலிவரி ஏற்கப்படவில்லை. பார்சல் இன்னும் வேண்டுமா அல்லது திருப்பி அனுப்ப வேண்டுமா?"),
    OPEN_LATER(
        "Hello! We could not deliver at the previous time. Which new date and slot would work for you?",
        "नमस्ते! पिछले समय पर डिलीवरी नहीं हो सकी। कौन सी नई तारीख और समय ठीक रहेगा?",
        "Namaste! Pichle time par delivery nahi ho payi. Kaunsi nayi date aur slot theek rahega?",
        "வணக்கம்! முந்தைய நேரத்தில் டெலிவரி செய்ய முடியவில்லை. எந்த புதிய தேதி மற்றும் நேரம் வசதியாக இருக்கும்?"),
    OPEN_COD(
        "Hello! We could not complete the cash-on-delivery attempt. Would you like another delivery attempt or to switch to prepaid?",
        "नमस्ते! कैश ऑन डिलीवरी पूरी नहीं हुई। दोबारा डिलीवरी चाहिए या ऑनलाइन भुगतान का अनुरोध करना है?",
        "Namaste! Cash on delivery poori nahi hui. Dobara delivery chahiye ya prepaid mein switch karna hai?",
        "வணக்கம்! பணம் கொடுத்து பெறும் டெலிவரி முடியவில்லை. மீண்டும் டெலிவரி வேண்டுமா அல்லது முன்பணம் செலுத்த மாற்ற வேண்டுமா?"),
    OPEN_DEFAULT(
        "Hello! I can help arrange another delivery attempt. Would you like to choose a date and delivery slot?",
        "नमस्ते! मैं दोबारा डिलीवरी कराने में मदद कर सकता हूँ। क्या आप तारीख और समय चुनना चाहेंगे?",
        "Namaste! Main dobara delivery arrange karne mein madad kar sakta hoon. Kya aap date aur slot chunna chahenge?",
        "வணக்கம்! மீண்டும் டெலிவரி செய்ய உதவுகிறேன். தேதி மற்றும் நேரத்தைத் தேர்வு செய்ய விரும்புகிறீர்களா?"),
    ADDRESS_INSTRUCTIONS(
        "Please send your corrected address, city and six-digit pincode; landmark is optional. For example: Address: 12 Example Road; City: Pune; Pincode: 411001; Landmark: near Example Park.",
        "कृपया सही पता, शहर और छह अंकों का पिनकोड भेजें; लैंडमार्क वैकल्पिक है। उदाहरण: पता: 12 Example Road; शहर: Pune; पिनकोड: 411001; लैंडमार्क: Example Park के पास।",
        "Sahi address, city aur 6 digit pincode bhejiye; landmark optional hai. Example: Address: 12 Example Road; City: Pune; Pincode: 411001; Landmark: near Example Park.",
        "சரியான முகவரி, நகரம், ஆறு இலக்க அஞ்சல் குறியீட்டை அனுப்புங்கள்; அடையாள இடம் விருப்பமானது. உதாரணம்: முகவரி: 12 Example Road; நகரம்: Pune; பின்கோடு: 411001; அடையாளம்: Example Park அருகில்."),
    ADDRESS_ALREADY(
        "An address correction was already submitted for this shipment. Please contact support for another change.",
        "इस पार्सल के लिए पता सुधार पहले ही भेजा जा चुका है। अन्य बदलाव के लिए सपोर्ट से संपर्क करें।",
        "Is parcel ka address correction pehle hi submit ho chuka hai. Dusre change ke liye support se contact karein.",
        "இந்த பார்சலுக்கான முகவரி மாற்றம் ஏற்கெனவே சமர்ப்பிக்கப்பட்டது. வேறு மாற்றத்திற்கு ஆதரவுக் குழுவைத் தொடர்புகொள்ளுங்கள்."),
    NO_ADDRESS_CHANGE(
        "No address change was made.",
        "पते में कोई बदलाव नहीं हुआ।",
        "Address mein koi change nahi hua.",
        "முகவரி மாற்றப்படவில்லை."),
    PIN_UNVERIFIED(
        "The pincode could not be verified as serviceable. Please provide another pincode.",
        "इस पिनकोड पर डिलीवरी की पुष्टि नहीं हो सकी। कृपया दूसरा पिनकोड बताइए।",
        "Is pincode par delivery verify nahi ho saki. Dusra pincode dijiye.",
        "இந்த பின்கோடில் டெலிவரி செய்ய முடியுமா என உறுதிப்படுத்த முடியவில்லை. வேறு பின்கோடை அனுப்புங்கள்."),
    ADDRESS_UPDATED(
        "Your corrected address has been submitted. Would you like to choose a new delivery date and slot?",
        "आपका सही पता भेज दिया गया है। क्या आप नई डिलीवरी तारीख और समय चुनना चाहेंगे?",
        "Sahi address submit ho gaya hai. Kya aap nayi delivery date aur slot chunna chahenge?",
        "திருத்தப்பட்ட முகவரி சமர்ப்பிக்கப்பட்டது. புதிய டெலிவரி தேதி மற்றும் நேரத்தைத் தேர்வு செய்ய விரும்புகிறீர்களா?"),
    PIN_FORMAT(
        "Please enter a valid six-digit Indian pincode.",
        "कृपया छह अंकों का सही भारतीय पिनकोड लिखें।",
        "Kripya sahi 6 digit Indian pincode dijiye.",
        "சரியான ஆறு இலக்க இந்திய பின்கோடை உள்ளிடுங்கள்."),
    ASK_CITY(
        "Which city is this address in?",
        "यह पता किस शहर में है?",
        "Yeh address kis city mein hai?",
        "இந்த முகவரி எந்த நகரத்தில் உள்ளது?"),
    ASK_PIN(
        "What is the six-digit pincode?",
        "छह अंकों का पिनकोड क्या है?",
        "6 digit pincode kya hai?",
        "ஆறு இலக்க பின்கோடு என்ன?"),
    PIN_UNSERVICEABLE(
        "This pincode is invalid or not serviceable. Please provide another pincode.",
        "यह पिनकोड गलत है या यहाँ डिलीवरी उपलब्ध नहीं है। कृपया दूसरा पिनकोड दें।",
        "Yeh pincode invalid hai ya delivery available nahi hai. Dusra pincode dijiye.",
        "இந்த பின்கோடு செல்லாது அல்லது டெலிவரி கிடைக்காது. வேறு பின்கோடை அனுப்புங்கள்."),
    CONFIRM_ADDRESS(
        "Please confirm the corrected address: %s Reply yes to submit or no to cancel.",
        "कृपया सही पते की पुष्टि करें: %s भेजने के लिए हाँ या रद्द करने के लिए नहीं लिखें।",
        "Sahi address confirm karein: %s Submit karne ke liye haan, cancel ke liye nahi likhein.",
        "திருத்தப்பட்ட முகவரியை உறுதிப்படுத்துங்கள்: %s சமர்ப்பிக்க ஆம், ரத்து செய்ய இல்லை என்று பதிலளிக்கவும்."),
    LANDMARK_NONE(
        ". You may add a landmark.",
        "। आप लैंडमार्क जोड़ सकते हैं।",
        ". Landmark add kar sakte hain.",
        ". அடையாள இடத்தைச் சேர்க்கலாம்."),
    LANDMARK_PRESENT(
        ", landmark: %s.",
        ", लैंडमार्क: %s।",
        ", landmark: %s.",
        ", அடையாள இடம்: %s."),
    CONFIRM_RTO(
        "Please confirm: do you want the parcel returned to the sender instead of delivered? Reply yes to confirm or no to keep it.",
        "कृपया पुष्टि करें: क्या पार्सल डिलीवर करने के बजाय भेजने वाले को वापस करना है? पुष्टि के लिए हाँ या रखने के लिए नहीं लिखें।",
        "Confirm karein: parcel deliver karne ke bajay sender ko wapas bhejna hai? Confirm karne ke liye haan, rakhne ke liye nahi likhein.",
        "உறுதிப்படுத்துங்கள்: பார்சலை டெலிவரி செய்வதற்குப் பதிலாக அனுப்பியவருக்கு திருப்பி அனுப்ப வேண்டுமா? ஆம் அல்லது இல்லை என்று பதிலளிக்கவும்."),
    CONFIRM_PREPAID(
        "Please confirm: should I request a switch to prepaid? Reply yes to submit or no to keep cash on delivery.",
        "कृपया पुष्टि करें: क्या प्रीपेड में बदलने का अनुरोध भेजूँ? हाँ लिखें या कैश ऑन डिलीवरी रखने के लिए नहीं लिखें।",
        "Confirm karein: prepaid mein switch ki request bheju? Submit ke liye haan, COD rakhne ke liye nahi likhein.",
        "உறுதிப்படுத்துங்கள்: முன்பணம் செலுத்தும் முறைக்கு மாற்றக் கோரிக்கை அனுப்பலாமா? அனுப்ப ஆம், பணம் கொடுத்து பெறும் முறையை வைத்திருக்க இல்லை என்று பதிலளிக்கவும்."),
    RTO_DONE(
        "Your return-to-sender request has been recorded. Thank you.",
        "पार्सल वापस भेजने का आपका अनुरोध दर्ज हो गया है। धन्यवाद।",
        "Parcel sender ko wapas bhejne ki request record ho gayi hai. Dhanyavaad.",
        "பார்சலை அனுப்பியவருக்கு திருப்பி அனுப்பும் கோரிக்கை பதிவு செய்யப்பட்டது. நன்றி."),
    PREPAID_LINK(
        "Your prepaid request has been submitted. Official payment link: %s. Payment is not yet confirmed.",
        "प्रीपेड अनुरोध भेज दिया गया है। आधिकारिक भुगतान लिंक: %s। भुगतान की पुष्टि अभी नहीं हुई है।",
        "Prepaid request submit ho gayi hai. Official payment link: %s. Payment abhi confirm nahi hua hai.",
        "முன்பணம் செலுத்தும் கோரிக்கை அனுப்பப்பட்டது. அதிகாரப்பூர்வ பணம் செலுத்தும் இணைப்பு: %s. பணம் செலுத்தியது இன்னும் உறுதி செய்யப்படவில்லை."),
    PREPAID_DONE(
        "Your request to switch to prepaid has been submitted. Please follow the official payment instructions. Would you like to choose another delivery slot?",
        "प्रीपेड में बदलने का अनुरोध भेज दिया गया है। आधिकारिक भुगतान निर्देशों का पालन करें। क्या आप दूसरी डिलीवरी का समय चुनना चाहेंगे?",
        "Prepaid switch ki request submit ho gayi hai. Official payment instructions follow karein. Kya dusra delivery slot chahiye?",
        "முன்பணம் செலுத்தும் முறைக்கு மாற்றும் கோரிக்கை சமர்ப்பிக்கப்பட்டது. அதிகாரப்பூர்வ கட்டண வழிமுறைகளைப் பின்பற்றுங்கள். வேறு டெலிவரி நேரம் தேர்வு செய்ய வேண்டுமா?"),
    STOP_PENDING(
        "Understood. We have stopped this chat. Your opt-out is recorded; the transport system update is pending.",
        "समझ गया। बातचीत रोक दी गई है। संदेश बंद करने का अनुरोध दर्ज है; परिवहन सिस्टम में अपडेट बाकी है।",
        "Samajh gaya. Chat band kar di hai. Opt-out record ho gaya hai; transport system update pending hai.",
        "புரிந்தது. உரையாடலை நிறுத்தியுள்ளோம். செய்திகளை நிறுத்தும் கோரிக்கை பதிவு செய்யப்பட்டது; போக்குவரத்து அமைப்பின் புதுப்பிப்பு நிலுவையில் உள்ளது."),
    STOP_DONE(
        "Understood. You have opted out of delivery messages.",
        "समझ गया। आपने डिलीवरी संदेश बंद कर दिए हैं।",
        "Samajh gaya. Aapke delivery messages band kar diye gaye hain.",
        "புரிந்தது. டெலிவரி செய்திகளைப் பெறுவதிலிருந்து விலகியுள்ளீர்கள்."),
    NEED_DATE_SLOT(
        "I need a valid delivery date and slot before I can submit the request.",
        "अनुरोध भेजने से पहले सही डिलीवरी तारीख और समय चाहिए।",
        "Request submit karne se pehle sahi date aur slot chahiye.",
        "கோரிக்கையைச் சமர்ப்பிக்க சரியான டெலிவரி தேதி மற்றும் நேரம் தேவை."),
    REATTEMPT_DONE(
        "Your delivery re-attempt is scheduled for %s in the %s slot.",
        "दोबारा डिलीवरी %s को %s के समय तय हो गई है।",
        "Dobara delivery %s ko %s ke slot mein schedule ho gayi hai.",
        "மீண்டும் டெலிவரி %s அன்று %s நேரத்தில் திட்டமிடப்பட்டுள்ளது."),
    REATTEMPT_ALREADY(
        "Your delivery re-attempt request was already submitted for %s in the %s slot.",
        "दोबारा डिलीवरी का अनुरोध %s को %s के समय के लिए पहले ही भेज दिया गया है।",
        "Dobara delivery ki request %s ko %s ke slot ke liye pehle hi submit ho chuki hai.",
        "மீண்டும் டெலிவரி செய்யும் கோரிக்கை %s அன்று %s நேரத்திற்கு ஏற்கெனவே சமர்ப்பிக்கப்பட்டது."),
    CONFIRM_REATTEMPT(
        "Please confirm: should I request another delivery attempt on %s during the %s slot? Reply yes to submit or no to cancel.",
        "कृपया पुष्टि करें: क्या %s को %s के समय दोबारा डिलीवरी का अनुरोध भेजूँ? हाँ या नहीं लिखें।",
        "Confirm karein: %s ko %s ke slot mein dobara delivery ki request bheju? Haan ya nahi likhein.",
        "உறுதிப்படுத்துங்கள்: %s அன்று %s நேரத்தில் மீண்டும் டெலிவரி கோரலாமா? ஆம் அல்லது இல்லை என்று பதிலளிக்கவும்.");

    private final String en, hi, hinglish, ta;
    LocalizedReply(String en, String hi, String hinglish, String ta) {
        this.en = en; this.hi = hi; this.hinglish = hinglish; this.ta = ta;
    }

    String render(ConversationLanguage language, Object... args) {
        String template = switch (language) {
            case ENGLISH -> en;
            case HINDI -> hi;
            case HINGLISH -> hinglish;
            case TAMIL -> ta;
        };
        return args.length == 0 ? template : template.formatted(args);
    }
}
