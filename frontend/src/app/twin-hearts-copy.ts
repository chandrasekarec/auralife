import type { Language } from "./i18n";

type TwinHeartsCopy = {
  heroEyebrow: string;
  heroTitle: string;
  heroCopy: string;
  heroImageAlt: string;
  heroFootnote: string;
  heroAction: string;
  introductionEyebrow: string;
  introductionTitle: string;
  introductionCopy: string;
  traditionNote: string;
  energyEyebrow: string;
  energyTitle: string;
  energyCopy: string;
  energyImageAlt: string;
  energyImageCaption: string;
  chakrasEyebrow: string;
  chakrasTitle: string;
  chakrasCopy: string;
  chakraSceneLabel: string;
  chakraNamesLabel: string;
  frontLabel: string;
  backLabel: string;
  selectedCenterLabel: string;
  selectedCenterTitleSuffix: string;
  chakraLocationLabel: string;
  chakraMeaningLabel: string;
  chakraReflectionLabel: string;
  chakraModelNote: string;
  preparationEyebrow: string;
  preparationTitle: string;
  preparationCopy: string;
  preparationImageAlt: string;
  preparationTips: string[];
  practiceEyebrow: string;
  practiceTitle: string;
  practiceCopy: string;
  steps: Array<{ title: string; copy: string }>;
  earthEyebrow: string;
  earthTitle: string;
  earthCopy: string;
  earthImageAlt: string;
  groundingTitle: string;
  groundingCopy: string;
  thanksgivingTitle: string;
  thanksgivingCopy: string;
  faqEyebrow: string;
  faqTitle: string;
  faqs: Array<{ question: string; answer: string }>;
  disclaimerTitle: string;
  disclaimerCopy: string;
  disclaimerLink: string;
  closingTitle: string;
  closingCopy: string;
  chakraLink: string;
};

const english: TwinHeartsCopy = {
  heroEyebrow: "A guided tradition of loving-kindness",
  heroTitle: "Meditation on Twin Hearts",
  heroCopy: "An introduction to a heart-centered meditation from the Pranic Healing tradition, with space for reflection, goodwill and a gentle return to the present.",
  heroImageAlt: "A person practising meditation in a calm, naturally lit wellness room.",
  heroFootnote: "Practice gently, with respect for your beliefs and personal boundaries.",
  heroAction: "Discover the practice",
  introductionEyebrow: "A contemplative practice",
  introductionTitle: "Two centers, one meditation",
  introductionCopy: "In this tradition, “Twin Hearts” refers to the Heart Chakra and the Crown Chakra. The method is associated with the teachings of Master Choa Kok Sui. The practice invites attention to qualities such as kindness and compassion, then turns toward inner stillness and light. Its spiritual language and interpretations can vary; this is offered as cultural and wellness education, not as a medical explanation.",
  traditionNote: "The descriptions on this page refer to traditional symbolism. Chakras and subtle energy are spiritual concepts, not anatomical structures or medical measures.",
  energyEyebrow: "The energy idea behind the name",
  energyTitle: "Heart and Crown in the tradition",
  energyCopy: "The Heart Chakra is often used as a symbol of warmth, care and connection. The Crown Chakra is commonly associated with spiritual awareness. In Twin Hearts meditation, these two centers provide a focus for reflection and for wishing well to the wider world.",
  energyImageAlt: "A seated meditator in a quiet wellness room illustrating the Heart and Crown meditation focus.",
  energyImageCaption: "An illustrative Twin Hearts energy map; it is not an anatomical diagram.",
  chakrasEyebrow: "Explore AuraLife’s chakra model",
  chakrasTitle: "Meet the two “hearts”",
  chakrasCopy: "Select either center to see how it is described in AuraLife’s existing illustrative chakra model. The wider model contains other centers; this page focuses only on the two relevant to Twin Hearts meditation.",
  chakraSceneLabel: "Interactive illustration highlighting the Heart and Crown Chakra",
  chakraNamesLabel: "The Heart and Crown Chakra",
  frontLabel: "Front",
  backLabel: "Back",
  selectedCenterLabel: "Selected center",
  selectedCenterTitleSuffix: " Chakra",
  chakraLocationLabel: "Model location",
  chakraMeaningLabel: "Traditional symbolism",
  chakraReflectionLabel: "Reflection",
  chakraModelNote: "This is a symbolic map for reflection and education. Interpretations differ between traditions.",
  preparationEyebrow: "Before you begin",
  preparationTitle: "Prepare a calm, comfortable space",
  preparationCopy: "Choose a quiet place where you can sit without needing to respond to anything around you. A chair or floor cushion is fine; let your posture feel steady rather than strained.",
  preparationImageAlt: "A small group practising quiet meditation together in a bright natural room.",
  preparationTips: [
    "Set aside a few undisturbed moments and silence notifications.",
    "Sit comfortably and let your breathing stay natural; do not force or hold it.",
    "Some versions include an invocation. You may use words that fit your own beliefs, or pause quietly instead.",
    "Move gently before or after if it feels comfortable, and stop if you feel unwell or uneasy.",
  ],
  practiceEyebrow: "A traditional sequence",
  practiceTitle: "A step-by-step meditation",
  practiceCopy: "Practices differ across teachers and recordings. This brief overview describes common themes without reproducing a guided script; take each step gently and adapt or pause whenever you wish.",
  steps: [
    { title: "Arrive and settle", copy: "Sit in a comfortable, stable position. Take a moment to notice your posture and surroundings, and allow the breath to find an easy rhythm." },
    { title: "Bring attention to the Heart and Crown", copy: "The traditional practice turns awareness first to the Heart Chakra and then to the Crown Chakra. You may reflect on kindness, compassion or a sense of connection; there is no need to force a particular feeling." },
    { title: "Offer a blessing to the Earth", copy: "Imagine the Earth as a small sphere and silently wish peace, understanding, safety and goodwill for people and living beings. Treat this as a contemplative intention, not a promise of an effect." },
    { title: "Rest with inner light", copy: "Some traditional versions invite the meditator to imagine a point of light and rest attention there, sometimes with a quiet mantra. You can instead follow a simple breath or sit in silence." },
    { title: "Return, ground and give thanks", copy: "Bring attention back to the body and the room. Notice the support beneath you, move your hands or feet, and take your time before standing. Close with a word of thanks, a personal prayer or a quiet pause." },
  ],
  earthEyebrow: "A blessing of care",
  earthTitle: "Blessing the Earth with goodwill",
  earthCopy: "A central part of the meditation is to picture the Earth and offer wishes of loving-kindness, peace and harmony. The blessing is a way to practise care and widen attention beyond oneself; it should not be understood as a guaranteed outcome.",
  earthImageAlt: "A person meditating peacefully outdoors among soft natural greenery.",
  groundingTitle: "Grounding after meditation",
  groundingCopy: "When you finish, return gradually to ordinary awareness. Feel your feet or seat supported, look around, stretch gently if you wish, and have water nearby. Avoid rushing into demanding activity if you would prefer a quiet moment.",
  thanksgivingTitle: "Close with thanksgiving",
  thanksgivingCopy: "Many versions include a closing expression of thanks. Use language that is comfortable for you, or simply acknowledge the time you took to reflect. There is no required religious form.",
  faqEyebrow: "A few helpful clarifications",
  faqTitle: "Frequently asked questions",
  faqs: [
    { question: "Does this meditation belong to a particular religion?", answer: "The practice has spiritual roots and may include an invocation, but no single religious identity is required to learn about it. You can use words that suit your own beliefs or sit quietly instead." },
    { question: "Do I need prior meditation experience?", answer: "No prior experience is needed to read about or gently try a simple meditation. You can keep the practice brief, use a chair, and pause whenever you choose." },
    { question: "Should I use a specific breathing technique?", answer: "This introduction does not prescribe one. Let your breathing remain comfortable and natural; do not force deep breaths or hold your breath. Stop if anything feels uncomfortable." },
    { question: "Can this replace medical or mental-health care?", answer: "No. Meditation on Twin Hearts is a spiritual and wellness practice, not a medical treatment. It does not diagnose, prevent or cure illness and is not a substitute for professional advice or care." },
    { question: "Is there anything I should avoid while practising?", answer: "Choose a safe place where you can sit undisturbed. Do not meditate while driving or operating equipment, and stop if you feel uncomfortable. If you have questions about whether a practice is suitable for you, consult a qualified healthcare professional." },
  ],
  disclaimerTitle: "Wellness disclaimer",
  disclaimerCopy: "Meditation on Twin Hearts is presented here for spiritual reflection and general wellness education. It is not a medical or mental-health treatment, and no health outcome is promised. It does not replace professional medical advice, diagnosis or treatment. For health concerns, consult a qualified healthcare professional and continue any care they recommend.",
  disclaimerLink: "Read the full wellness disclaimer",
  closingTitle: "Explore at your own pace",
  closingCopy: "Take what is useful as a gentle reflection, and leave anything that does not feel right for you.",
  chakraLink: "Explore AuraLife’s 11 Chakra guide",
};

const tamil: TwinHeartsCopy = {
  heroEyebrow: "அன்பும் நல்வாழ்த்தும் கொண்ட தியான மரபு",
  heroTitle: "இரட்டை இதய தியானம்",
  heroCopy: "பிராணிக் ஹீலிங் மரபிலுள்ள இதயத்தை மையமாகக் கொண்ட தியானத்தை அறிந்துகொள்ளுங்கள்; சிந்தனை, நல்வாழ்த்து, நிகழ்காலத்திற்குத் திரும்புதல் ஆகியவற்றுக்கு இதில் இடமுண்டு.",
  heroImageAlt: "அமைதியான, இயற்கை ஒளி நிறைந்த சுகாதார அறையில் தியானிக்கும் ஒருவர்.",
  heroFootnote: "உங்கள் நம்பிக்கைகளையும் தனிப்பட்ட எல்லைகளையும் மதித்து மெதுவாகப் பயிற்சி செய்யுங்கள்.",
  heroAction: "பயிற்சியை அறியுங்கள்",
  introductionEyebrow: "சிந்தனைக்கான ஒரு பயிற்சி",
  introductionTitle: "இரு மையங்கள், ஒரு தியானம்",
  introductionCopy: "இந்த மரபில் “இரட்டை இதயம்” என்பது இதயச் சக்கரத்தையும் உச்சிச் சக்கரத்தையும் குறிக்கிறது. இந்த முறை Master Choa Kok Sui அவர்களின் போதனைகளுடன் தொடர்புபடுத்தப்படுகிறது. அன்பு, கருணை போன்ற பண்புகளைக் கவனித்து, பின்னர் உள் அமைதி மற்றும் ஒளியை நோக்கிச் செல்வதற்கு இந்தப் பயிற்சி அழைக்கிறது. ஆன்மீக மொழியும் விளக்கங்களும் மாறுபடலாம்; இது கலாச்சார மற்றும் நலவாழ்வு கல்விக்காக மட்டுமே, மருத்துவ விளக்கம் அல்ல.",
  traditionNote: "இங்குள்ள விளக்கங்கள் பாரம்பரியக் குறியீடுகளைப் பற்றியவை. சக்கரங்களும் நுட்ப ஆற்றலும் ஆன்மீகக் கருத்துகள்; உடற்கூறியல் அமைப்புகளோ மருத்துவ அளவீடுகளோ அல்ல.",
  energyEyebrow: "பெயருக்குப் பின்னுள்ள ஆற்றல் கருத்து",
  energyTitle: "மரபில் இதயமும் உச்சியும்",
  energyCopy: "இதயச் சக்கரம் அன்பு, அக்கறை, தொடர்பு ஆகியவற்றின் குறியீடாகக் கருதப்படுகிறது. உச்சிச் சக்கரம் ஆன்மீக விழிப்புணர்வுடன் தொடர்புபடுத்தப்படுகிறது. இரட்டை இதய தியானத்தில், இந்த இரண்டு மையங்களும் சிந்தனைக்கும் உலக நலனுக்கான நல்வாழ்த்துக்கும் கவனப் புள்ளிகளாக அமைகின்றன.",
  energyImageAlt: "இதயமும் உச்சிச் சக்கரமும் பற்றிய தியானக் கருத்தைச் சுட்டிக்காட்டும் அமைதியான தியானி.",
  energyImageCaption: "இரட்டை இதய ஆற்றல் வரைபடம்; இது உடற்கூறியல் வரைபடம் அல்ல.",
  chakrasEyebrow: "AuraLife சக்கர மாதிரியை அறியுங்கள்",
  chakrasTitle: "இரு “இதயங்களை” அறிந்துகொள்ளுங்கள்",
  chakrasCopy: "AuraLife-இன் தற்போதைய விளக்கச் சக்கர மாதிரியில் ஒவ்வொரு மையமும் எவ்வாறு விவரிக்கப்படுகிறது என்பதைப் பார்க்கத் தேர்ந்தெடுக்கவும். விரிவான மாதிரியில் மற்ற மையங்களும் உள்ளன; இந்தப் பக்கம் இரட்டை இதய தியானத்துடன் தொடர்புடைய இரண்டில் மட்டும் கவனம் செலுத்துகிறது.",
  chakraSceneLabel: "இதயச் சக்கரத்தையும் உச்சிச் சக்கரத்தையும் காட்டும் ஊடாடும் விளக்கம்",
  chakraNamesLabel: "இதயச் சக்கரமும் உச்சிச் சக்கரமும்",
  frontLabel: "முன்புறம்",
  backLabel: "பின்புறம்",
  selectedCenterLabel: "தேர்ந்தெடுக்கப்பட்ட மையம்",
  selectedCenterTitleSuffix: " சக்கரம்",
  chakraLocationLabel: "மாதிரியில் அமைவிடம்",
  chakraMeaningLabel: "பாரம்பரியக் குறியீடு",
  chakraReflectionLabel: "சிந்தனை",
  chakraModelNote: "இது சிந்தனைக்கும் கல்விக்கும் உதவும் குறியீட்டு வரைபடம். விளக்கங்கள் மரபுக்கு ஏற்ப மாறுபடும்.",
  preparationEyebrow: "தொடங்குவதற்கு முன்",
  preparationTitle: "அமைதியான, வசதியான இடத்தைத் தயாரிக்கவும்",
  preparationCopy: "சுற்றியுள்ளவற்றுக்கு உடனே பதிலளிக்க வேண்டிய அவசியமில்லாத அமைதியான இடத்தைத் தேர்ந்தெடுக்கவும். நாற்காலியிலோ தரை விரிப்பிலோ அமரலாம்; சிரமமில்லாமல் நிலையாக இருப்பதே முக்கியம்.",
  preparationImageAlt: "ஒளியான இயற்கையான அறையில் அமைதியாகத் தியானிக்கும் சிறு குழுவினர்.",
  preparationTips: [
    "சில இடையூறில்லாத நேரத்தை ஒதுக்கி, அறிவிப்புகளை அமைதிப்படுத்துங்கள்.",
    "வசதியாக அமர்ந்து, மூச்சை இயல்பாக விடுங்கள்; வற்புறுத்தவோ நிறுத்தவோ வேண்டாம்.",
    "சில மரபு வடிவங்களில் தொடக்க அழைப்பு இடம்பெறும். உங்கள் நம்பிக்கைக்கு ஏற்ற சொற்களைப் பயன்படுத்தலாம் அல்லது அமைதியாக இருக்கலாம்.",
    "வசதியாக இருந்தால் முன்போ பின்போ மெதுவாக அசையுங்கள்; உடல்நலமில்லையென அல்லது அசௌகரியமாக உணர்ந்தால் நிறுத்துங்கள்.",
  ],
  practiceEyebrow: "ஒரு பாரம்பரிய வரிசை",
  practiceTitle: "படிப்படியாக ஒரு தியானம்",
  practiceCopy: "ஆசிரியர்கள் மற்றும் ஒலிப்பதிவுகளுக்கு ஏற்ப பயிற்சிகள் மாறுபடும். வழிநடத்தும் உரையை அப்படியே வழங்காமல், பொதுவான கருப்பொருள்களை மட்டும் இந்த அறிமுகம் கூறுகிறது; ஒவ்வொரு படியையும் மெதுவாகச் செய்து, விருப்பப்படி மாற்றவோ நிறுத்தவோலாம்.",
  steps: [
    { title: "அமர்ந்து அமைதியடையுங்கள்", copy: "வசதியான, நிலையான நிலையில் அமருங்கள். உங்கள் உட்காரும் நிலை மற்றும் சுற்றுப்புறத்தைக் கவனித்து, மூச்சு இயல்பான ஓட்டத்தைக் கண்டடைய சிறிது நேரம் கொடுங்கள்." },
    { title: "இதயத்தையும் உச்சியையும் கவனியுங்கள்", copy: "பாரம்பரியப் பயிற்சி முதலில் இதயச் சக்கரத்திற்கும் பின்னர் உச்சிச் சக்கரத்திற்கும் கவனத்தைத் திருப்புகிறது. அன்பு, கருணை அல்லது தொடர்புணர்வு குறித்து சிந்திக்கலாம்; குறிப்பிட்ட உணர்வை வற்புறுத்தத் தேவையில்லை." },
    { title: "பூமிக்கு நல்வாழ்த்து வழங்குங்கள்", copy: "பூமியை ஒரு சிறிய கோளமாகக் கற்பனை செய்து, மக்களுக்கும் உயிரினங்களுக்கும் அமைதி, புரிதல், பாதுகாப்பு, நல்வாழ்வு கிடைக்க மனதில் வாழ்த்துங்கள். இதை சிந்தனை நோக்கமாகவே கருதுங்கள்; உறுதியான விளைவாக அல்ல." },
    { title: "உள் ஒளியில் கவனம் செலுத்துங்கள்", copy: "சில பாரம்பரிய வடிவங்கள் ஒளிப்புள்ளியை மனதில் கற்பனை செய்து அதில் கவனம் செலுத்தச் சொல்கின்றன; சிலவற்றில் மென்மையான மந்திரமும் இடம்பெறும். அதற்குப் பதிலாக மூச்சைக் கவனிக்கவோ அமைதியாக அமரவோலாம்." },
    { title: "திரும்பி, நிலைபெற்று, நன்றி கூறுங்கள்", copy: "உடலுக்கும் அறைக்கும் கவனத்தை மெதுவாகத் திருப்புங்கள். தரை அல்லது இருக்கையின் ஆதரவை உணர்ந்து, கைகளையும் கால்களையும் அசைத்து, எழுவதற்கு முன் நேரம் எடுத்துக்கொள்ளுங்கள். நன்றி சொல்லி, தனிப்பட்ட பிரார்த்தனை செய்து அல்லது அமைதியாக இருந்து நிறைவு செய்யுங்கள்." },
  ],
  earthEyebrow: "அக்கறையுடன் வழங்கும் நல்வாழ்த்து",
  earthTitle: "பூமிக்கு நல்வாழ்த்தை வழங்குதல்",
  earthCopy: "தியானத்தின் முக்கிய அம்சமாக பூமியைக் கற்பனை செய்து அன்பு, அமைதி, நல்லிணக்கம் ஆகியவற்றை மனதில் வாழ்த்துவது இடம்பெறுகிறது. இது அக்கறையைப் பயிற்சி செய்து, நம்மைத் தாண்டிய உலகைக் கவனிக்கும் வழி; உறுதியான பலனைத் தரும் என்ற வாக்குறுதி அல்ல.",
  earthImageAlt: "மென்மையான இயற்கை பசுமை சூழலில் அமைதியாகத் தியானிக்கும் ஒருவர்.",
  groundingTitle: "தியானத்திற்குப் பின் நிலைபெறுதல்",
  groundingCopy: "முடித்ததும் அன்றாட விழிப்புணர்விற்கு மெதுவாகத் திரும்புங்கள். பாதங்கள் அல்லது இருக்கையின் ஆதரவை உணர்ந்து, சுற்றிப் பாருங்கள், விருப்பமிருந்தால் மெதுவாக நீட்டுங்கள்; அருகில் தண்ணீர் வைத்துக்கொள்ளலாம். அமைதியான நேரம் வேண்டுமெனில் உடனே அவசரப் பணிக்குச் செல்லாதீர்கள்.",
  thanksgivingTitle: "நன்றியுடன் நிறைவு செய்யுங்கள்",
  thanksgivingCopy: "பல வடிவங்களில் இறுதியில் நன்றி தெரிவிப்பது இடம்பெறும். உங்களுக்கு வசதியான சொற்களைப் பயன்படுத்துங்கள் அல்லது சிந்திக்க எடுத்த நேரத்தை மனதில் பாராட்டுங்கள். குறிப்பிட்ட மதச் சடங்கு கட்டாயமில்லை.",
  faqEyebrow: "சில தெளிவான விளக்கங்கள்",
  faqTitle: "அடிக்கடி கேட்கப்படும் கேள்விகள்",
  faqs: [
    { question: "இந்தத் தியானம் ஒரு குறிப்பிட்ட மதத்தைச் சார்ந்ததா?", answer: "இந்தப் பயிற்சிக்கு ஆன்மீக வேர்கள் உள்ளன; தொடக்க அழைப்பும் இருக்கலாம். ஆனால் இதைப் பற்றி அறிய ஒரு மத அடையாளம் கட்டாயமில்லை. உங்கள் நம்பிக்கைக்கு ஏற்ற சொற்களைப் பயன்படுத்தலாம் அல்லது அமைதியாக இருக்கலாம்." },
    { question: "முன்பே தியான அனுபவம் வேண்டுமா?", answer: "ஒரு எளிய தியானத்தைப் பற்றி அறியவோ மெதுவாக முயற்சி செய்யவோ முன் அனுபவம் தேவையில்லை. குறுகிய நேரம் பயிற்சி செய்து, நாற்காலியில் அமர்ந்து, விருப்பப்படி நிறுத்தலாம்." },
    { question: "குறிப்பிட்ட மூச்சுப் பயிற்சி செய்ய வேண்டுமா?", answer: "இந்த அறிமுகம் குறிப்பிட்ட மூச்சு முறையைப் பரிந்துரைக்கவில்லை. மூச்சை வசதியாகவும் இயல்பாகவும் விடுங்கள்; ஆழமாக வற்புறுத்தவோ நிறுத்தவோ வேண்டாம். அசௌகரியமாக இருந்தால் நிறுத்துங்கள்." },
    { question: "இது மருத்துவ அல்லது மனநலப் பராமரிப்புக்கு மாற்றாகுமா?", answer: "இல்லை. இரட்டை இதய தியானம் ஆன்மீக மற்றும் நலவாழ்வு பயிற்சி; மருத்துவச் சிகிச்சை அல்ல. இது நோயைக் கண்டறியவோ தடுக்கவோ குணப்படுத்தாது; தொழில்முறை ஆலோசனை அல்லது பராமரிப்புக்கு மாற்றாகாது." },
    { question: "பயிற்சியின்போது எதைத் தவிர்க்க வேண்டும்?", answer: "அமைதியாக அமரக்கூடிய பாதுகாப்பான இடத்தைத் தேர்ந்தெடுக்கவும். வாகனம் ஓட்டும்போதோ இயந்திரங்களை இயக்கும்போதோ தியானிக்காதீர்கள்; அசௌகரியமாக உணர்ந்தால் நிறுத்துங்கள். பயிற்சி உங்களுக்கு ஏற்றதா என்ற கேள்வி இருந்தால் தகுதியான சுகாதார நிபுணரை அணுகுங்கள்." },
  ],
  disclaimerTitle: "நலவாழ்வு மறுப்பு அறிவிப்பு",
  disclaimerCopy: "இங்கு இரட்டை இதய தியானம் ஆன்மீக சிந்தனை மற்றும் பொதுவான நலவாழ்வு கல்விக்காக வழங்கப்படுகிறது. இது மருத்துவ அல்லது மனநலச் சிகிச்சை அல்ல; எந்த உடல்நலப் பலனும் உறுதி செய்யப்படவில்லை. தொழில்முறை மருத்துவ ஆலோசனை, நோயறிதல் அல்லது சிகிச்சைக்கு இது மாற்றாகாது. உடல்நலக் கவலைகளுக்கு தகுதியான சுகாதார நிபுணரை அணுகி, அவர்கள் பரிந்துரைக்கும் பராமரிப்பைத் தொடருங்கள்.",
  disclaimerLink: "முழு நலவாழ்வு மறுப்பு அறிவிப்பைப் படியுங்கள்",
  closingTitle: "உங்கள் வேகத்தில் ஆராயுங்கள்",
  closingCopy: "மென்மையான சிந்தனைக்குப் பயன்படுவதை மட்டும் எடுத்துக்கொள்ளுங்கள்; உங்களுக்கு சரியாகத் தோன்றாததை விட்டுவிடலாம்.",
  chakraLink: "AuraLife-இன் 11 சக்கர வழிகாட்டியைப் பாருங்கள்",
};

const tanglish: TwinHeartsCopy = {
  heroEyebrow: "Loving-kindness-ai base pannura traditional meditation",
  heroTitle: "Meditation on Twin Hearts",
  heroCopy: "Pranic Healing tradition-la irukkira heart-centered meditation-ai introduce pannum page idhu. Reflection, goodwill, present moment-kku gentle-aa thirumburadhukku space irukku.",
  heroImageAlt: "A calm natural-light wellness room-la meditation pannura oru person.",
  heroFootnote: "Unga belief-um personal boundaries-um respect panni gentle-aa practice pannunga.",
  heroAction: "Practice-ai therinjukkonga",
  introductionEyebrow: "Reflection-kkaana oru practice",
  introductionTitle: "Rendu centers, oru meditation",
  introductionCopy: "Indha tradition-la “Twin Hearts” enbadhu Heart Chakra-um Crown Chakra-um-ai refer pannudhu. Indha method Master Choa Kok Sui-oda teachings-oda connect pannappadudhu. Kindness, compassion maadhiri qualities mela attention vechu, appuram inner stillness-um light-um nokki thirumba indha practice invite pannudhu. Spiritual language-um interpretations-um maaralaam; idhu cultural matrum wellness education-kkaaga, medical explanation illa.",
  traditionNote: "Indha page-la irukkira descriptions traditional symbolism pathi. Chakras-um subtle energy-um spiritual concepts; anatomical structures-o medical measurements-o illa.",
  energyEyebrow: "Indha peyarukku pinnadi irukkira energy idea",
  energyTitle: "Tradition-la Heart-um Crown-um",
  energyCopy: "Heart Chakra warmth, care, connection-oda symbol-aa common-aa paarkkappadudhu. Crown Chakra spiritual awareness-oda connect pannappadudhu. Twin Hearts meditation-la, reflection-kum wider world-kku goodwill wish pannuradhukkum indha rendu centers focus-a irukkum.",
  energyImageAlt: "Quiet wellness room-la seated meditator, Heart and Crown meditation focus.",
  energyImageCaption: "Twin Hearts energy map; anatomical diagram illa.",
  chakrasEyebrow: "AuraLife chakra model-ai explore pannunga",
  chakrasTitle: "Indha rendu “hearts”-ai therinjukkonga",
  chakrasCopy: "AuraLife-oda existing illustrative chakra model-la ovvoru center eppadi describe pannappadudhu-nu paakka select pannunga. Wider model-la matra centers-um irukku; indha page Twin Hearts meditation-kku relevant-aana rendu centers-la mattum focus pannudhu.",
  chakraSceneLabel: "Heart Chakra-um Crown Chakra-um highlight pannura interactive illustration",
  chakraNamesLabel: "Heart Chakra matrum Crown Chakra",
  frontLabel: "Munpakkam",
  backLabel: "Pinpakkam",
  selectedCenterLabel: "Select panna center",
  selectedCenterTitleSuffix: " Chakra",
  chakraLocationLabel: "Model-la irukkira idam",
  chakraMeaningLabel: "Traditional symbolism",
  chakraReflectionLabel: "Reflection",
  chakraModelNote: "Idhu reflection-um education-um-kkaana symbolic map. Interpretations tradition-ku tradition maarum.",
  preparationEyebrow: "Start pannuradhukku munnaadi",
  preparationTitle: "Calm-aana comfortable space ready pannunga",
  preparationCopy: "Yaarukkum immediate-aa respond panna thevai illaadha quiet place choose pannunga. Chair-la alladhu floor cushion-la ukkaaralaam; strain illaama steady-aa irukkaradhu mukkiyam.",
  preparationImageAlt: "Bright natural room-la quiet meditation practice pannura small group.",
  preparationTips: [
    "Konjam uninterrupted time set panni notifications-ai silence pannunga.",
    "Comfortable-aa ukkaandhu breathing-ai natural-aa vidunga; force pannavo hold pannavo vendaam.",
    "Sila versions-la invocation irukkalaam. Unga belief-ku suit aagura words use pannalaam, illaina quiet-aa irukkalaam.",
    "Comfortable-aa irundha munnaadi alladhu pinnaadi gentle-aa move pannunga; unwell alladhu uneasy-aa feel aana stop pannunga.",
  ],
  practiceEyebrow: "Oru traditional sequence",
  practiceTitle: "Step-by-step meditation",
  practiceCopy: "Teachers-um recordings-um poruthu practices maaralaam. Guided script-ai copy pannaama, common themes-ai mattum indha short overview describe pannudhu; ovvoru step-aiyum gentle-aa pannunga, virumbina adjust pannalaam alladhu pause pannalaam.",
  steps: [
    { title: "Vandhu settle aagunga", copy: "Comfortable-aana stable position-la ukkaarunga. Posture-um surroundings-um notice panni, breathing easy rhythm-ai find panna konjam time kudunga." },
    { title: "Heart-um Crown-um mela attention kondu vaanga", copy: "Traditional practice, mudhalil Heart Chakra-vukkum appuram Crown Chakra-vukkum attention thiruppum. Kindness, compassion alladhu connection feeling pathi reflect pannalaam; oru specific feeling-ai force panna thevai illa." },
    { title: "Earth-kku blessing kudunga", copy: "Earth-ai oru small sphere-aa imagine panni, people-um living beings-um peace, understanding, safety, goodwill-oda irukka manasukkulla wish pannunga. Idhai contemplative intention-aa mattum paarkkavum; guaranteed effect-nu illa." },
    { title: "Inner light-oda amaidhiya irunga", copy: "Sila traditional versions oru light point-ai imagine panni adhil attention rest panna sollum; sila versions-la quiet mantra irukkalaam. Illaina simple breath-ai follow pannalaam alladhu silence-la irukkalaam." },
    { title: "Thirumbi, ground aagi, thanks sollunga", copy: "Attention-ai body-kkum room-kkum thiruppunga. Floor alladhu seat support-ai feel panni, hands/feet-ai move panni, ezhundhirukka time edunga. Thanks solli, unga prayer panni, alladhu quiet pause-la close pannalaam." },
  ],
  earthEyebrow: "Akkarai-oda oru blessing",
  earthTitle: "Goodwill-oda Earth-ai bless pannunga",
  earthCopy: "Earth-ai imagine panni loving-kindness, peace, harmony-ai wish pannuradhu indha meditation-oda central part. Idhu care-ai practice panni, namma self-ai thaandi wider world-ai notice pannura vazhi; guaranteed outcome-nu artham illa.",
  earthImageAlt: "Soft natural greenery-la peaceful-a meditation pannura oru person.",
  groundingTitle: "Meditation-kku apram grounding",
  groundingCopy: "Mudichadhum normal awareness-kku gradual-aa thirumbunga. Feet alladhu seat support-ai feel panni, room-ai paarunga, virumbina gentle-aa stretch pannunga; water pakkathula vachukkalaam. Quiet moment venumna udane demanding activity-kku rush panna vendaam.",
  thanksgivingTitle: "Thanksgiving-oda close pannunga",
  thanksgivingCopy: "Pala versions-la closing thanks irukkum. Ungalukku comfortable-aana language use pannunga alladhu reflect panna edutha time-ai acknowledge pannunga. Specific religious form compulsory illa.",
  faqEyebrow: "Sila useful clarifications",
  faqTitle: "Adikkadi ketkappadum kelvigal",
  faqs: [
    { question: "Indha meditation oru specific religion-oda belong aagudha?", answer: "Indha practice-ku spiritual roots irukku; invocation irukkalaam. Aana idhai learn panna specific religious identity thevai illa. Unga belief-ku suit aagura words use pannalaam alladhu quiet-aa irukkalaam." },
    { question: "Already meditation experience venuma?", answer: "Simple meditation-ai pathi padikkavo gentle-aa try pannavo prior experience thevai illa. Short-aa practice pannalaam, chair use pannalaam, virumbumbodhu pause pannalaam." },
    { question: "Specific breathing technique use pannanuma?", answer: "Indha introduction specific breathing method-ai recommend pannala. Breathing comfortable-aa, natural-aa irukkattum; force pannavo hold pannavo vendaam. Uncomfortable-aa irundha stop pannunga." },
    { question: "Medical alladhu mental-health care-ku idhu replacement-aa?", answer: "Illa. Meditation on Twin Hearts spiritual-um wellness-um saarntha practice; medical treatment illa. Illness-ai diagnose, prevent, cure pannaadhu; professional advice alladhu care-ku replacement illa." },
    { question: "Practice pannumbodhu edhai avoid pannanum?", answer: "Amaidhiya ukkaara safe-aana place choose pannunga. Drive pannumbodho equipment operate pannumbodho meditate pannaadheenga; uncomfortable-aa feel aana stop pannunga. Practice ungalukku suitable-aa-nu question irundha qualified healthcare professional-ai consult pannunga." },
  ],
  disclaimerTitle: "Wellness disclaimer",
  disclaimerCopy: "Indha page-la Meditation on Twin Hearts spiritual reflection-um general wellness education-um-kkaaga explain pannappadudhu. Idhu medical alladhu mental-health treatment illa; health outcome guarantee pannala. Professional medical advice, diagnosis, treatment-ku replacement illa. Health concerns irundha qualified healthcare professional-ai consult panni, avanga recommend pannura care-ai continue pannunga.",
  disclaimerLink: "Full wellness disclaimer-ai padiyunga",
  closingTitle: "Unga pace-la explore pannunga",
  closingCopy: "Gentle reflection-kku useful-aa irukkiradhai eduthukkonga; ungalukku right-aa feel aagaadhadhai vittudalaam.",
  chakraLink: "AuraLife-oda 11 Chakra guide-ai explore pannunga",
};

const hindi: TwinHeartsCopy = {
  heroEyebrow: "प्रेम और सद्भावना का निर्देशित पारंपरिक अभ्यास",
  heroTitle: "ट्विन हार्ट्स ध्यान",
  heroCopy: "प्राणिक हीलिंग परंपरा के हृदय-केंद्रित ध्यान का परिचय, जिसमें आत्मचिंतन, सद्भावना और वर्तमान में सहजता से लौटने की जगह है।",
  heroImageAlt: "शांत, प्राकृतिक रोशनी वाले वेलनेस कक्ष में ध्यान करता एक व्यक्ति।",
  heroFootnote: "अपने विश्वासों और व्यक्तिगत सीमाओं का सम्मान करते हुए सहजता से अभ्यास करें।",
  heroAction: "अभ्यास को जानें",
  introductionEyebrow: "आत्मचिंतन का अभ्यास",
  introductionTitle: "दो केंद्र, एक ध्यान",
  introductionCopy: "इस परंपरा में “ट्विन हार्ट्स” हृदय चक्र और सहस्रार चक्र को कहते हैं। यह विधि मास्टर चोआ कोक सुई की शिक्षाओं से जुड़ी है। इस अभ्यास में पहले दयालुता और करुणा जैसे गुणों पर ध्यान दिया जाता है, फिर आंतरिक शांति और प्रकाश की ओर बढ़ते हैं। आध्यात्मिक भाषा और व्याख्याएँ अलग हो सकती हैं; यह सांस्कृतिक और वेलनेस शिक्षा के लिए है, चिकित्सा व्याख्या नहीं।",
  traditionNote: "इस पृष्ठ के विवरण पारंपरिक प्रतीकों का संदर्भ देते हैं। चक्र और सूक्ष्म ऊर्जा आध्यात्मिक अवधारणाएँ हैं, शरीर-रचना की संरचनाएँ या चिकित्सा माप नहीं।",
  energyEyebrow: "नाम के पीछे की ऊर्जा अवधारणा",
  energyTitle: "परंपरा में हृदय और सहस्रार",
  energyCopy: "हृदय चक्र को अक्सर अपनत्व, देखभाल और जुड़ाव का प्रतीक माना जाता है। सहस्रार चक्र आम तौर पर आध्यात्मिक जागरूकता से जुड़ा है। ट्विन हार्ट्स ध्यान में, ये दोनों केंद्र आत्मचिंतन और व्यापक दुनिया के कल्याण की कामना पर ध्यान लगाने में मदद करते हैं।",
  energyImageAlt: "शांत वेलनेस कक्ष में बैठा ध्यानकर्ता, जो हृदय और सहस्रार पर ध्यान का प्रतीक है।",
  energyImageCaption: "ट्विन हार्ट्स ऊर्जा मानचित्र का उदाहरण; यह शरीर-रचना का चित्र नहीं है।",
  chakrasEyebrow: "AuraLife का चक्र मॉडल देखें",
  chakrasTitle: "दो “हृदयों” से मिलें",
  chakrasCopy: "AuraLife के मौजूदा उदाहरणात्मक चक्र मॉडल में किसी केंद्र का वर्णन देखने के लिए उसे चुनें। विस्तृत मॉडल में अन्य केंद्र भी हैं; यह पृष्ठ ट्विन हार्ट्स ध्यान से जुड़े दो केंद्रों पर ही केंद्रित है।",
  chakraSceneLabel: "हृदय और सहस्रार चक्र को दर्शाता इंटरैक्टिव चित्र",
  chakraNamesLabel: "हृदय चक्र और सहस्रार चक्र",
  frontLabel: "सामने",
  backLabel: "पीछे",
  selectedCenterLabel: "चुना गया केंद्र",
  selectedCenterTitleSuffix: " चक्र",
  chakraLocationLabel: "मॉडल में स्थान",
  chakraMeaningLabel: "पारंपरिक प्रतीकात्मक अर्थ",
  chakraReflectionLabel: "चिंतन",
  chakraModelNote: "यह चिंतन और शिक्षा के लिए एक प्रतीकात्मक मानचित्र है। परंपराओं के अनुसार व्याख्याएँ अलग-अलग होती हैं।",
  preparationEyebrow: "शुरू करने से पहले",
  preparationTitle: "शांत और आरामदायक जगह तैयार करें",
  preparationCopy: "ऐसी शांत जगह चुनें जहाँ आपको आसपास की किसी चीज़ का तुरंत जवाब न देना पड़े। कुर्सी या फ़र्श पर बैठ सकते हैं; आपका आसन सहज और स्थिर हो, तनावपूर्ण नहीं।",
  preparationImageAlt: "एक उजले, प्राकृतिक कमरे में शांति से ध्यान करता छोटा समूह।",
  preparationTips: [
    "कुछ निर्बाध समय निकालें और सूचनाएँ बंद कर दें।",
    "आराम से बैठें और साँस को स्वाभाविक रहने दें; उसे ज़बरदस्ती न लें या रोकें नहीं।",
    "कुछ रूपों में आह्वान शामिल होता है। आप अपने विश्वासों के अनुकूल शब्द कह सकते हैं या चुपचाप बैठ सकते हैं।",
    "सहज लगे तो पहले या बाद में हल्की गति करें; अस्वस्थ या बेचैन महसूस हो तो रुक जाएँ।",
  ],
  practiceEyebrow: "एक पारंपरिक क्रम",
  practiceTitle: "चरण-दर-चरण ध्यान",
  practiceCopy: "शिक्षकों और रिकॉर्डिंग के अनुसार अभ्यास अलग हो सकता है। यह संक्षिप्त परिचय निर्देशित पाठ को दोहराने के बजाय सामान्य विषय बताता है; हर चरण सहजता से करें और चाहें तो बदलें या रोकें।",
  steps: [
    { title: "आकर सहज हो जाएँ", copy: "आरामदायक और स्थिर स्थिति में बैठें। अपने आसन और आसपास के माहौल को महसूस करें और साँस को सहज लय पाने के लिए थोड़ा समय दें।" },
    { title: "हृदय और सहस्रार पर ध्यान दें", copy: "पारंपरिक अभ्यास पहले हृदय चक्र और फिर सहस्रार चक्र पर ध्यान ले जाता है। दयालुता, करुणा या जुड़ाव की भावना पर विचार कर सकते हैं; किसी विशेष भावना को ज़बरदस्ती लाने की ज़रूरत नहीं।" },
    { title: "पृथ्वी के लिए मंगलकामना करें", copy: "पृथ्वी को एक छोटे गोले के रूप में कल्पना करें और मन ही मन लोगों तथा सभी जीवों के लिए शांति, समझ, सुरक्षा और सद्भावना की कामना करें। इसे आत्मचिंतन का इरादा समझें, किसी निश्चित प्रभाव का वादा नहीं।" },
    { title: "आंतरिक प्रकाश के साथ ठहरें", copy: "कुछ पारंपरिक रूपों में प्रकाश-बिंदु की कल्पना करके उस पर ध्यान टिकाने को कहा जाता है; कभी-कभी शांत मंत्र भी होता है। इसके बजाय सरल साँस पर ध्यान दें या मौन में बैठें।" },
    { title: "लौटें, स्थिर हों और धन्यवाद दें", copy: "ध्यान को शरीर और कमरे की ओर वापस लाएँ। अपने नीचे के सहारे को महसूस करें, हाथ-पैर हिलाएँ और खड़े होने से पहले समय लें। धन्यवाद, निजी प्रार्थना या शांत विराम के साथ समाप्त करें।" },
  ],
  earthEyebrow: "देखभाल की मंगलकामना",
  earthTitle: "सद्भावना के साथ पृथ्वी के लिए मंगलकामना",
  earthCopy: "ध्यान का एक मुख्य भाग पृथ्वी की कल्पना करके प्रेमपूर्ण दयालुता, शांति और सद्भाव की कामना करना है। यह देखभाल का अभ्यास करने और स्वयं से आगे की दुनिया पर ध्यान देने का तरीका है; इसे निश्चित परिणाम न समझें।",
  earthImageAlt: "मुलायम प्राकृतिक हरियाली के बीच शांतिपूर्वक ध्यान करता एक व्यक्ति।",
  groundingTitle: "ध्यान के बाद वर्तमान में लौटना",
  groundingCopy: "समाप्त होने पर धीरे-धीरे सामान्य जागरूकता में लौटें। पैरों या सीट का सहारा महसूस करें, आसपास देखें, चाहें तो हल्का खिंचाव करें और पास में पानी रखें। यदि कुछ शांत समय चाहिए तो तुरंत कठिन काम में न लगें।",
  thanksgivingTitle: "कृतज्ञता के साथ समाप्त करें",
  thanksgivingCopy: "कई रूपों में अंत में धन्यवाद दिया जाता है। आपके लिए सहज भाषा इस्तेमाल करें या आत्मचिंतन के लिए निकाले गए समय को स्वीकार करें। किसी खास धार्मिक रीति की आवश्यकता नहीं है।",
  faqEyebrow: "कुछ उपयोगी स्पष्टीकरण",
  faqTitle: "अक्सर पूछे जाने वाले प्रश्न",
  faqs: [
    { question: "क्या यह ध्यान किसी खास धर्म से जुड़ा है?", answer: "इस अभ्यास की आध्यात्मिक जड़ें हैं और इसमें आह्वान शामिल हो सकता है, लेकिन इसे जानने के लिए किसी एक धर्म से जुड़ा होना ज़रूरी नहीं है। अपने विश्वासों के अनुरूप शब्द कहें या चुपचाप बैठें।" },
    { question: "क्या ध्यान का पहले से अनुभव होना चाहिए?", answer: "सरल ध्यान के बारे में पढ़ने या सहजता से आज़माने के लिए पहले अनुभव की ज़रूरत नहीं है। अभ्यास छोटा रखें, कुर्सी पर बैठें और जब चाहें रुकें।" },
    { question: "क्या कोई खास श्वास तकनीक अपनानी चाहिए?", answer: "यह परिचय किसी खास तकनीक का निर्देश नहीं देता। साँस को सहज और स्वाभाविक रहने दें; गहरी साँस लेने के लिए ज़ोर न डालें और साँस न रोकें। असहज लगे तो रुक जाएँ।" },
    { question: "क्या यह चिकित्सा या मानसिक स्वास्थ्य देखभाल का विकल्प है?", answer: "नहीं। ट्विन हार्ट्स ध्यान आध्यात्मिक और वेलनेस अभ्यास है, चिकित्सा उपचार नहीं। यह बीमारी का निदान, रोकथाम या इलाज नहीं करता और पेशेवर सलाह या देखभाल का विकल्प नहीं है।" },
    { question: "अभ्यास के दौरान किन बातों से बचना चाहिए?", answer: "ऐसी सुरक्षित जगह चुनें जहाँ आप बिना बाधा बैठ सकें। वाहन चलाते या उपकरण चलाते समय ध्यान न करें और असहज महसूस हो तो रुक जाएँ। अभ्यास आपके लिए उपयुक्त है या नहीं, इस बारे में सवाल हों तो योग्य स्वास्थ्य सेवा पेशेवर से सलाह लें।" },
  ],
  disclaimerTitle: "वेलनेस अस्वीकरण",
  disclaimerCopy: "यहाँ ट्विन हार्ट्स ध्यान को आध्यात्मिक आत्मचिंतन और सामान्य वेलनेस शिक्षा के लिए प्रस्तुत किया गया है। यह चिकित्सा या मानसिक स्वास्थ्य उपचार नहीं है और किसी स्वास्थ्य परिणाम का वादा नहीं किया जाता। यह पेशेवर चिकित्सा सलाह, निदान या उपचार का विकल्प नहीं है। स्वास्थ्य संबंधी चिंता होने पर योग्य स्वास्थ्य सेवा पेशेवर से सलाह लें और उनकी सुझाई देखभाल जारी रखें।",
  disclaimerLink: "पूरा वेलनेस अस्वीकरण पढ़ें",
  closingTitle: "अपनी गति से जानें",
  closingCopy: "जो उपयोगी लगे उसे सहज चिंतन के रूप में अपनाएँ और जो आपको ठीक न लगे उसे छोड़ दें।",
  chakraLink: "AuraLife की 11 चक्रों की मार्गदर्शिका देखें",
};

export const twinHeartsCopy: Record<Language, TwinHeartsCopy> = {
  en: english,
  ta: tamil,
  tx: tanglish,
  hi: hindi,
};
