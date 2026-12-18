import type { Language } from "./i18n";

type PranicHealingCopy = {
  navLabel: string;
  heroEyebrow: string;
  heroTitle: string;
  heroCopy: string;
  heroImageAlt: string;
  heroFooter: string;
  heroLink: string;
  overviewEyebrow: string;
  overviewTitle: string;
  overviewCopy: string;
  pranaTitle: string;
  pranaCopy: string;
  auraTitle: string;
  auraCopy: string;
  principlesNote: string;
  energyEyebrow: string;
  energyTitle: string;
  energyCopy: string;
  auraModelTitle: string;
  auraModelCopy: string;
  channelsTitle: string;
  channelsCopy: string;
  channels: Array<{ name: string; copy: string }>;
  chakraEyebrow: string;
  chakraTitle: string;
  chakraCopy: string;
  chakraModelNote: string;
  chakraNamesLabel: string;
  frontLabel: string;
  backLabel: string;
  sceneLabel: string;
  chakraSelectLabel: string;
  selectedLabel: string;
  locationLabel: string;
  meaningLabel: string;
  reflectionLabel: string;
  chakraLink: string;
  stagesEyebrow: string;
  stagesTitle: string;
  stagesCopy: string;
  stages: Array<{ title: string; copy: string }>;
  intentionEyebrow: string;
  intentionTitle: string;
  intentions: string[];
  sessionEyebrow: string;
  sessionTitle: string;
  sessionCopy: string;
  sessionSteps: Array<{ title: string; copy: string }>;
  comparisonEyebrow: string;
  comparisonTitle: string;
  comparisonCopy: string;
  comparisonLabel: string;
  comparisonColumns: [string, string, string];
  comparisons: Array<[string, string, string]>;
  faqEyebrow: string;
  faqTitle: string;
  faqs: Array<{ question: string; answer: string }>;
  disclaimerTitle: string;
  disclaimerCopy: string;
  disclaimerLink: string;
  finalEyebrow: string;
  finalTitle: string;
  finalCopy: string;
  bookingLink: string;
};

const english: PranicHealingCopy = {
  navLabel: "Pranic Healing",
  heroEyebrow: "A thoughtful introduction to energy awareness",
  heroTitle: "Pranic Healing – Explore the Art of Energy Awareness",
  heroCopy: "Discover the traditional ideas of prana, the energy body and mindful self-reflection through a calm, complementary wellness lens.",
  heroImageAlt: "A person seated in meditation, surrounded by a soft golden aura.",
  heroFooter: "Traditional energy concepts, approached with curiosity and care.",
  heroLink: "Explore the experience",
  overviewEyebrow: "A practice rooted in tradition",
  overviewTitle: "A gentle way to explore energy awareness",
  overviewCopy: "Pranic Healing is a complementary practice that works with ideas of subtle energy found in several spiritual traditions. It offers a framework for reflection and well-being—not a medical assessment or a replacement for healthcare.",
  pranaTitle: "What does Prana mean?",
  pranaCopy: "Prana is a Sanskrit word commonly translated as “life force” or “vital energy.” In yogic and other Indian traditions, it describes a subtle principle associated with life and vitality. Interpretations vary; it is not the same as a measurable substance in modern anatomy.",
  auraTitle: "The Aura: an energy-body idea",
  auraCopy: "In energy traditions, the aura is described as a subtle field around and through the body. It can be a contemplative way to speak about presence and energetic awareness, rather than a physical structure that can be diagnosed.",
  principlesNote: "These descriptions introduce traditional and spiritual models. They are not established anatomical structures, and understandings differ across lineages.",
  energyEyebrow: "Explore the energy model",
  energyTitle: "Aura, channels and the chakra map",
  energyCopy: "Many energy traditions use maps of an aura, energy pathways and chakras to describe subtle experience. Explore AuraLife’s illustrative extended model below; it brings together eleven centers already featured across the site.",
  auraModelTitle: "Aura",
  auraModelCopy: "A traditional image of a subtle field that invites attention to presence, surroundings and personal reflection.",
  channelsTitle: "Energy channels",
  channelsCopy: "Some yogic traditions describe nadis as pathways through which prana is understood to move. They are traditional concepts, not nerves, blood vessels or other anatomical channels.",
  channels: [
    { name: "Sushumna", copy: "Often described as a central pathway in yogic models, associated with the body's midline." },
    { name: "Ida", copy: "A traditional pathway commonly drawn along one side of the central channel." },
    { name: "Pingala", copy: "A complementary pathway commonly drawn along the other side." },
  ],
  chakraEyebrow: "An interactive AuraLife model",
  chakraTitle: "Meet the 11 chakras",
  chakraCopy: "Select a glowing center to explore its traditional symbolism and a gentle reflection. The extended eleven-center map is illustrative; chakra systems vary between traditions.",
  chakraModelNote: "This extended eleven-center map is an educational illustration. Chakra models and interpretations vary across traditions.",
  chakraNamesLabel: "Names of the eleven chakra centers",
  frontLabel: "Front",
  backLabel: "Back",
  sceneLabel: "Interactive illustration of the eleven chakra centers on a seated person",
  chakraSelectLabel: "Choose a chakra center",
  selectedLabel: "Selected center",
  locationLabel: "Model location",
  meaningLabel: "Traditional symbolism",
  reflectionLabel: "Reflection",
  chakraLink: "Explore the complete chakra guide",
  stagesEyebrow: "A traditional three-stage framework",
  stagesTitle: "The practice, in three stages",
  stagesCopy: "In Pranic Healing teachings, sessions are commonly described through these steps. The language explains the tradition, not a medical process or guaranteed outcome.",
  stages: [
    { title: "Scanning", copy: "A practitioner uses the tradition’s approach to observe the energy field and identify areas to focus on. This is an energetic interpretation, not a diagnosis." },
    { title: "Cleansing", copy: "The tradition describes clearing or releasing perceived stagnant or congested energy as a preparatory step." },
    { title: "Energizing", copy: "The practice then describes directing fresh prana toward selected areas, according to its teachings and the session’s intention." },
  ],
  intentionEyebrow: "Personal, non-medical intentions",
  intentionTitle: "What might bring you to explore?",
  intentions: ["Relaxation", "Self-awareness", "Mindfulness", "Quiet reflection", "Spiritual exploration", "A moment to pause"],
  sessionEyebrow: "A considered, respectful experience",
  sessionTitle: "What to expect from a session",
  sessionCopy: "Every session and person is different. You can ask questions, share what feels comfortable, and agree on boundaries before beginning.",
  sessionSteps: [
    { title: "Before · arrive as you are", copy: "Share what you hope to explore, ask about the approach and session format, and mention any boundaries or access needs. There is no need to prepare a special belief or expectation." },
    { title: "During · take part at your pace", copy: "The practitioner can explain each step as it happens. Traditional Pranic Healing is generally described as a non-contact practice; confirm the format with your practitioner and speak up if anything feels uncomfortable." },
    { title: "After · make space to reflect", copy: "Take a quiet moment to notice your own experience and ask any follow-up questions. There is no prescribed response or guaranteed result; continue ordinary health care as needed." },
  ],
  comparisonEyebrow: "Different paths, different traditions",
  comparisonTitle: "How does it compare?",
  comparisonCopy: "These brief descriptions are general introductions, not strict definitions. Methods and beliefs can differ by teacher and tradition.",
  comparisonLabel: "Comparison of five wellness practices",
  comparisonColumns: ["Practice", "A traditional focus", "Typical form"],
  comparisons: [
    ["Pranic Healing", "Subtle energy concepts, including scanning, cleansing and energizing.", "A practitioner-guided complementary session; traditionally non-contact."],
    ["Reiki", "A Japanese spiritual practice often described in terms of universal life energy.", "A practitioner-guided session, often with light touch or hands held above the body; approaches vary."],
    ["Meditation", "Training attention, awareness or contemplation.", "A person-led practice that may use silence, breath, a phrase or guided focus."],
    ["Pranayama", "Yogic practices for observing and regulating the breath.", "Breathing techniques, typically practised with mindful attention."],
    ["Yoga", "A broad family of practices that can include movement, breath and meditation.", "A class or individual practice; styles and physical demands vary."],
  ],
  faqEyebrow: "Clear answers, with care",
  faqTitle: "Frequently asked questions",
  faqs: [
    { question: "Will there be physical touch?", answer: "Traditional Pranic Healing is generally described as non-contact, with the practitioner working around the body. Please confirm the session format in advance and discuss any personal boundaries." },
    { question: "What should I wear?", answer: "Choose comfortable everyday clothing. You can ask about the setting before booking; changing clothes is not part of the traditional practice." },
    { question: "Do I need to follow a religion or belief?", answer: "No particular religious belief is required to learn about the practice. Its language has spiritual roots, and you are welcome to ask questions or engage only with what feels appropriate to you." },
    { question: "How many sessions should I have?", answer: "There is no universal schedule or guaranteed outcome. If you choose to explore a session, discuss your preferences directly with the practitioner and decide what feels right for you." },
    { question: "Can this replace medical treatment?", answer: "No. Pranic Healing is complementary wellness education and practice. It does not diagnose, treat or cure illness and must not replace medical advice, diagnosis or treatment." },
  ],
  disclaimerTitle: "A note about wellness and medical care",
  disclaimerCopy: "Pranic Healing is a complementary wellness practice rooted in traditional energy concepts. It is not a medical treatment, does not diagnose or cure conditions, and does not replace professional medical advice, diagnosis or care. For health concerns, consult a qualified healthcare professional and continue any care they recommend.",
  disclaimerLink: "Read our full wellness disclaimer",
  finalEyebrow: "Your path, at your pace",
  finalTitle: "Explore Your Wellness Journey",
  finalCopy: "If you would like to learn more or ask about a session, take the next step when it feels right for you.",
  bookingLink: "Book a Session",
};

const tamil: PranicHealingCopy = {
  navLabel: "பிராணிக் ஹீலிங்",
  heroEyebrow: "ஆற்றல் விழிப்புணர்வுக்கான ஓர் அறிமுகம்",
  heroTitle: "பிராணிக் ஹீலிங் – ஆற்றல் விழிப்புணர்வின் கலையை அறிதல்",
  heroCopy: "பிராணா, ஆற்றல் உடல், கவனமுள்ள சுயபரிசீலனை ஆகிய பாரம்பரியக் கருத்துகளை அமைதியான துணை நலவாழ்வு பார்வையில் அறிந்துகொள்ளுங்கள்.",
  heroImageAlt: "மென்மையான தங்க ஒளிவட்டத்துடன் தியானத்தில் அமர்ந்திருக்கும் ஒருவர்.",
  heroFooter: "பாரம்பரிய ஆற்றல் கருத்துகளை ஆர்வத்துடனும் அக்கறையுடனும் அணுகுங்கள்.",
  heroLink: "அனுபவத்தை அறியுங்கள்",
  overviewEyebrow: "மரபில் வேரூன்றிய பயிற்சி",
  overviewTitle: "ஆற்றல் விழிப்புணர்வை மென்மையாக ஆராயும் வழி",
  overviewCopy: "பிராணிக் ஹீலிங் என்பது பல ஆன்மீக மரபுகளில் காணப்படும் நுட்ப ஆற்றல் கருத்துகளை அடிப்படையாகக் கொண்ட துணை பயிற்சி. இது சிந்தனைக்கும் நலவாழ்வுக்கும் ஒரு கட்டமைப்பை வழங்குகிறது; மருத்துவ மதிப்பீடோ சுகாதாரப் பராமரிப்புக்கு மாற்றோ அல்ல.",
  pranaTitle: "பிராணா என்றால் என்ன?",
  pranaCopy: "“பிராணா” என்பது சமஸ்கிருதச் சொல்; பொதுவாக “உயிர் சக்தி” அல்லது “வாழ்வாற்றல்” என்று பொருள் கொள்ளப்படுகிறது. யோக மற்றும் பிற இந்திய மரபுகளில், உயிர் மற்றும் உற்சாகத்துடன் தொடர்புடைய நுட்பக் கொள்கையை இது குறிக்கிறது. விளக்கங்கள் மாறுபடும்; நவீன உடற்கூறியலில் அளவிடப்படும் பொருளுடன் இது ஒன்றல்ல.",
  auraTitle: "ஒளிவட்டம்: ஆற்றல் உடல் பற்றிய கருத்து",
  auraCopy: "ஆற்றல் மரபுகளில், உடலைச் சுற்றியும் உடலினூடாகவும் இருக்கும் நுட்பப் புலமாக ஒளிவட்டம் விவரிக்கப்படுகிறது. இருப்புணர்வு மற்றும் ஆற்றல் விழிப்புணர்வு குறித்து சிந்திக்க உதவும் பாரம்பரிய மொழி இது; நோயறியக்கூடிய உடல் அமைப்பு அல்ல.",
  principlesNote: "இந்த விளக்கங்கள் பாரம்பரிய மற்றும் ஆன்மீக மாதிரிகளை அறிமுகப்படுத்துகின்றன. இவை நிறுவப்பட்ட உடற்கூறியல் அமைப்புகள் அல்ல; மரபுகளுக்கு ஏற்ப புரிதல்கள் மாறும்.",
  energyEyebrow: "ஆற்றல் மாதிரியை ஆராயுங்கள்",
  energyTitle: "ஒளிவட்டம், ஆற்றல் வழிகள், சக்கர வரைபடம்",
  energyCopy: "பல ஆற்றல் மரபுகள் நுட்ப அனுபவத்தை விவரிக்க ஒளிவட்டம், ஆற்றல் வழிகள், சக்கரங்கள் ஆகியவற்றின் வரைபடங்களைப் பயன்படுத்துகின்றன. தளத்தின் பிற பகுதிகளிலும் இடம்பெறும் பதினொரு மையங்களைக் கொண்ட AuraLife-இன் விளக்க மாதிரியை கீழே காணுங்கள்.",
  auraModelTitle: "ஒளிவட்டம்",
  auraModelCopy: "இருப்புணர்வு, சுற்றுப்புறம், தனிப்பட்ட சிந்தனை ஆகியவற்றில் கவனம் செலுத்த அழைக்கும் நுட்பப் புலம் பற்றிய பாரம்பரிய உருவகம்.",
  channelsTitle: "ஆற்றல் வழிகள்",
  channelsCopy: "சில யோக மரபுகள், பிராணா நகர்வதாகக் கருதப்படும் பாதைகளாக நாடிகளை விவரிக்கின்றன. இவை நரம்புகள், இரத்த நாளங்கள் அல்லது பிற உடற்கூறியல் வழிகள் அல்ல; பாரம்பரியக் கருத்துகள்.",
  channels: [
    { name: "சுஷும்னா", copy: "யோக மாதிரிகளில் மையப் பாதையாக விவரிக்கப்படுகிறது; உடலின் நடுக்கோட்டுடன் தொடர்புபடுத்தப்படுகிறது." },
    { name: "இடா", copy: "மையப் பாதையின் ஒரு பக்கமாக வரையப்படும் பாரம்பரிய ஆற்றல் வழி." },
    { name: "பிங்கலா", copy: "மற்றொரு பக்கமாக வரையப்படும் அதனுடன் இணையான பாரம்பரிய ஆற்றல் வழி." },
  ],
  chakraEyebrow: "ஊடாடும் AuraLife மாதிரி",
  chakraTitle: "11 சக்கரங்களை அறிந்துகொள்ளுங்கள்",
  chakraCopy: "ஒளிரும் மையத்தைத் தேர்ந்தெடுத்து அதன் பாரம்பரியக் குறியீட்டையும் சிந்தனைத் தூண்டலையும் அறியுங்கள். பதினொரு மையங்களைக் கொண்ட இந்த விரிவாக்கப்பட்ட வரைபடம் விளக்கத்திற்கானது; சக்கர முறைகள் மரபுக்கு ஏற்ப மாறுபடும்.",
  chakraModelNote: "இந்த விரிவாக்கப்பட்ட பதினொரு மைய வரைபடம் கல்விக்கான விளக்கம் மட்டுமே. சக்கர மாதிரிகளும் விளக்கங்களும் மரபுகளுக்கு ஏற்ப மாறும்.",
  chakraNamesLabel: "பதினொரு சக்கர மையங்களின் பெயர்கள்",
  frontLabel: "முன்புறம்",
  backLabel: "பின்புறம்",
  sceneLabel: "அமர்ந்திருக்கும் நபரின் பதினொரு சக்கர மையங்களைக் காட்டும் ஊடாடும் விளக்கம்",
  chakraSelectLabel: "சக்கர மையத்தைத் தேர்ந்தெடுக்கவும்",
  selectedLabel: "தேர்ந்தெடுக்கப்பட்ட மையம்",
  locationLabel: "மாதிரியில் அமைவிடம்",
  meaningLabel: "பாரம்பரியக் குறியீடு",
  reflectionLabel: "சிந்தனை",
  chakraLink: "முழுமையான சக்கர வழிகாட்டியைப் பாருங்கள்",
  stagesEyebrow: "மரபில் கூறப்படும் மூன்று படிகள்",
  stagesTitle: "மூன்று படிகளில் பயிற்சி",
  stagesCopy: "பிராணிக் ஹீலிங் போதனைகளில் அமர்வுகள் பொதுவாக இந்தப் படிகளாக விவரிக்கப்படுகின்றன. இவை அந்த மரபின் சொற்கள்; மருத்துவச் செயல்முறையோ உறுதியான பலனோ அல்ல.",
  stages: [
    { title: "ஸ்கேனிங்", copy: "ஆற்றல் புலத்தை கவனித்து, கவனம் செலுத்த வேண்டிய பகுதிகளை அறிய மரபின் முறையைப் பயிற்சியாளர் பயன்படுத்துகிறார். இது ஆற்றல் சார்ந்த விளக்கம் மட்டுமே; மருத்துவ நோயறிதல் அல்ல." },
    { title: "சுத்திகரித்தல்", copy: "தேங்கியதாக அல்லது நெரிசலாகக் கருதப்படும் ஆற்றலை அகற்றுதல் அல்லது விடுவித்தல் தயாரிப்பு படியாக இந்த மரபில் விவரிக்கப்படுகிறது." },
    { title: "ஆற்றலூட்டுதல்", copy: "பின்னர், பயிற்சியின் நோக்கம் மற்றும் போதனைகளுக்கு ஏற்ப தேர்ந்தெடுக்கப்பட்ட பகுதிகளுக்கு புதிய பிராணாவை வழிநடத்துவதாக இந்த முறை விவரிக்கிறது." },
  ],
  intentionEyebrow: "தனிப்பட்ட, மருத்துவமல்லாத நோக்கங்கள்",
  intentionTitle: "எதை ஆராய விரும்புகிறீர்கள்?",
  intentions: ["ஓய்வு", "சுய விழிப்புணர்வு", "நினைவுடன் இருத்தல்", "அமைதியான சிந்தனை", "ஆன்மீக ஆராய்ச்சி", "சிறிது நின்று கவனித்தல்"],
  sessionEyebrow: "மரியாதையுடனான அனுபவம்",
  sessionTitle: "அமர்வில் என்ன எதிர்பார்க்கலாம்?",
  sessionCopy: "ஒவ்வொரு நபரின் அனுபவமும் அமர்வும் தனித்துவமானது. தொடங்குவதற்கு முன் கேள்விகள் கேட்கவும், உங்களுக்கு வசதியானதைப் பகிரவும், எல்லைகளை ஒப்புக்கொள்ளவும் முடியும்.",
  sessionSteps: [
    { title: "முன்பு · இயல்பாக வாருங்கள்", copy: "நீங்கள் ஆராய விரும்புவதைப் பகிர்ந்து, அணுகுமுறை மற்றும் அமர்வு முறையைப் பற்றி கேளுங்கள். தனிப்பட்ட எல்லைகள் அல்லது அணுகல் தேவைகளையும் தெரிவிக்கலாம். சிறப்பு நம்பிக்கையோ எதிர்பார்ப்போ தேவையில்லை." },
    { title: "நடுவில் · உங்கள் வேகத்தில் பங்கேற்கவும்", copy: "ஒவ்வொரு படியையும் பயிற்சியாளர் விளக்கலாம். பாரம்பரிய பிராணிக் ஹீலிங் பொதுவாகத் தொடாத பயிற்சியாக விவரிக்கப்படுகிறது; அமர்வு முறையை முன்கூட்டியே உறுதிசெய்து, ஏதேனும் வசதியில்லையெனில் தெரிவிக்கவும்." },
    { title: "பிறகு · சிந்திக்க இடமளிக்கவும்", copy: "உங்கள் அனுபவத்தை கவனிக்க அமைதியான நேரம் எடுத்துக்கொண்டு, மேலதிகக் கேள்விகளைக் கேளுங்கள். குறிப்பிட்ட எதிர்வினையோ உறுதியான பலனோ இல்லை; தேவையான வழக்கமான சுகாதாரப் பராமரிப்பைத் தொடருங்கள்." },
  ],
  comparisonEyebrow: "வேறுபட்ட பாதைகள், வேறுபட்ட மரபுகள்",
  comparisonTitle: "மற்ற பயிற்சிகளுடன் என்ன வேறுபாடு?",
  comparisonCopy: "இவை பொதுவான அறிமுகங்கள்; கடுமையான வரையறைகள் அல்ல. ஆசிரியர் மற்றும் மரபுக்கு ஏற்ப முறைகளும் நம்பிக்கைகளும் மாறலாம்.",
  comparisonLabel: "ஐந்து நலவாழ்வு பயிற்சிகளின் ஒப்பீடு",
  comparisonColumns: ["பயிற்சி", "பாரம்பரிய கவனம்", "பொதுவான முறை"],
  comparisons: [
    ["பிராணிக் ஹீலிங்", "ஸ்கேனிங், சுத்திகரித்தல், ஆற்றலூட்டுதல் உள்ளிட்ட நுட்ப ஆற்றல் கருத்துகள்.", "பயிற்சியாளர் வழிநடத்தும் துணை அமர்வு; பாரம்பரியமாகத் தொடாத முறை."],
    ["ரெய்கி", "உலகளாவிய உயிர் ஆற்றல் என விவரிக்கப்படும் ஜப்பானிய ஆன்மீகப் பயிற்சி.", "பயிற்சியாளர் வழிநடத்தும் அமர்வு; மென்மையான தொடுதல் அல்லது உடலுக்கு மேலே கைகளை வைத்தல் இருக்கலாம்; முறைகள் மாறுபடும்."],
    ["தியானம்", "கவனம், விழிப்புணர்வு அல்லது சிந்தனையைப் பயிற்சி செய்தல்.", "அமைதி, மூச்சு, சொல் அல்லது வழிநடத்தப்பட்ட கவனத்தைப் பயன்படுத்தும் தனிப்பட்ட பயிற்சி."],
    ["பிராணாயாமம்", "மூச்சைக் கவனித்து ஒழுங்குபடுத்தும் யோகப் பயிற்சிகள்.", "பொதுவாக விழிப்புணர்வுடன் மேற்கொள்ளப்படும் மூச்சுப் பயிற்சிகள்."],
    ["யோகா", "அசைவு, மூச்சு, தியானம் ஆகியவற்றை உள்ளடக்கக்கூடிய பல்வேறு பயிற்சிகள்.", "வகுப்பு அல்லது தனிப்பட்ட பயிற்சி; பாணியும் உடல் தேவைகளும் மாறுபடும்."],
  ],
  faqEyebrow: "தெளிவான பதில்கள்",
  faqTitle: "அடிக்கடி கேட்கப்படும் கேள்விகள்",
  faqs: [
    { question: "உடல் தொடுதல் இருக்குமா?", answer: "பாரம்பரிய பிராணிக் ஹீலிங் பொதுவாகத் தொடாத முறையாக விவரிக்கப்படுகிறது; பயிற்சியாளர் உடலைச் சுற்றி செயல்படுவார். அமர்வு முறையை முன்கூட்டியே உறுதிசெய்து, உங்கள் தனிப்பட்ட எல்லைகளைப் பகிரவும்." },
    { question: "என்ன உடை அணிய வேண்டும்?", answer: "உங்களுக்கு வசதியான அன்றாட உடையை அணியுங்கள். முன்பதிவுக்கு முன் சூழல் பற்றி கேட்கலாம்; பாரம்பரிய முறையில் உடை மாற்றுவது இடம்பெறாது." },
    { question: "மதம் அல்லது நம்பிக்கையைப் பின்பற்ற வேண்டுமா?", answer: "இந்தப் பயிற்சியை அறிய குறிப்பிட்ட மத நம்பிக்கை தேவையில்லை. இதன் மொழிக்கு ஆன்மீக வேர்கள் உள்ளன; உங்களுக்கு ஏற்ற அம்சங்களைப் பற்றி மட்டும் கேட்டு அறியலாம்." },
    { question: "எத்தனை அமர்வுகள் தேவை?", answer: "அனைவருக்கும் பொருந்தும் அட்டவணையோ உறுதியான பலனோ இல்லை. அமர்வை ஆராய விரும்பினால், உங்கள் விருப்பங்களைப் பயிற்சியாளருடன் நேரடியாகப் பேசி, உங்களுக்கு ஏற்றதை முடிவு செய்யுங்கள்." },
    { question: "இது மருத்துவ சிகிச்சைக்கு மாற்றாகுமா?", answer: "இல்லை. பிராணிக் ஹீலிங் துணை நலவாழ்வு பயிற்சியும் கல்வியும் ஆகும். இது நோயைக் கண்டறியவோ, சிகிச்சையளிக்கவோ, குணப்படுத்தவோாது; மருத்துவ ஆலோசனை, நோயறிதல் அல்லது சிகிச்சைக்கு மாற்றாகக் கூடாது." },
  ],
  disclaimerTitle: "நலவாழ்வு மற்றும் மருத்துவப் பராமரிப்பு குறிப்பு",
  disclaimerCopy: "பிராணிக் ஹீலிங் பாரம்பரிய ஆற்றல் கருத்துகளில் வேரூன்றிய துணை நலவாழ்வு பயிற்சி. இது மருத்துவச் சிகிச்சை அல்ல; நோயைக் கண்டறியவோ குணப்படுத்தவோாது; தொழில்முறை மருத்துவ ஆலோசனை, நோயறிதல் அல்லது பராமரிப்புக்கு மாற்றாகாது. உடல்நலக் கவலைகளுக்கு தகுதியான சுகாதார நிபுணரை அணுகி, அவர்கள் பரிந்துரைக்கும் பராமரிப்பைத் தொடருங்கள்.",
  disclaimerLink: "முழு நலவாழ்வு மறுப்பு அறிவிப்பைப் படியுங்கள்",
  finalEyebrow: "உங்கள் பாதை, உங்கள் வேகத்தில்",
  finalTitle: "உங்கள் நலவாழ்வு பயணத்தை ஆராயுங்கள்",
  finalCopy: "மேலும் அறியவோ அமர்வு பற்றி கேட்கவோ விரும்பினால், உங்களுக்கு சரியானதாகத் தோன்றும்போது அடுத்த படியை எடுங்கள்.",
  bookingLink: "அமர்வை முன்பதிவு செய்யுங்கள்",
};

const tanglish: PranicHealingCopy = {
  navLabel: "Pranic Healing",
  heroEyebrow: "Energy awareness pathi oru thoughtful introduction",
  heroTitle: "Pranic Healing – Energy Awareness kalaiyai explore pannunga",
  heroCopy: "Prana, energy body, mindful self-reflection pathina traditional ideas-ai calm-aana complementary wellness perspective-la therinjukkonga.",
  heroImageAlt: "Soft golden aura-oda dhiyanathula amarndhirukkira oru person.",
  heroFooter: "Traditional energy concepts-ai curiosity-um care-um-oda explore pannunga.",
  heroLink: "Session experience-ai explore pannunga",
  overviewEyebrow: "Tradition-la veroonriya practice",
  overviewTitle: "Energy awareness-ai gentle-a explore pannura vazhi",
  overviewCopy: "Pranic Healing enbadhu pala spiritual traditions-la irukkira subtle energy concepts-ai base pannura complementary practice. Reflection-um well-being-um explore panna oru framework; idhu medical assessment-um healthcare-ku replacement-um illa.",
  pranaTitle: "Prana-na enna?",
  pranaCopy: "Prana enbadhu Sanskrit word; common-aa “life force” alladhu “vital energy” nu translate pannuvaanga. Yogic matrum matra Indian traditions-la, life-um vitality-um-oda connect aana subtle principle-ai describe pannudhu. Interpretations maaralaam; modern anatomy-la measure pannura substance-oda idhu same illa.",
  auraTitle: "Aura: energy body pathina idea",
  auraCopy: "Energy traditions-la, body-ai suthi-um body-kulla-um irukkira subtle field-aa aura describe pannuvaanga. Presence-um energy awareness-um pathi reflect panna traditional language idhu; diagnose panna koodiya physical structure illa.",
  principlesNote: "Indha descriptions traditional matrum spiritual models-ai introduce pannudhu. Idhu established anatomical structures illa; lineage-ku lineage understanding maarum.",
  energyEyebrow: "Energy model-ai explore pannunga",
  energyTitle: "Aura, channels, chakra map",
  energyCopy: "Subtle experience-ai explain panna pala energy traditions, aura, energy pathways, chakras-oda maps use pannuvaanga. Site-la vera edathulayum irukkira 11 centers-ai include pannura AuraLife-oda illustrative model-ai keezhe explore pannunga.",
  auraModelTitle: "Aura",
  auraModelCopy: "Presence, surroundings, personal reflection mela attention kondu vara invite pannura subtle field pathina traditional image.",
  channelsTitle: "Energy channels",
  channelsCopy: "Sila yogic traditions, prana move aagudhu-nu sollappadum pathways-ai nadis-nu describe pannum. Idhu nerves, blood vessels alladhu vera anatomical channels illa; traditional concepts.",
  channels: [
    { name: "Sushumna", copy: "Yogic models-la central pathway-aa describe pannuvaanga; body-oda midline-oda connect pannuvaanga." },
    { name: "Ida", copy: "Central channel-oda oru side-la draw pannura traditional pathway." },
    { name: "Pingala", copy: "Opposite side-la draw pannura complementary traditional pathway." },
  ],
  chakraEyebrow: "Interactive AuraLife model",
  chakraTitle: "11 Chakras-ai sandhikkalaam",
  chakraCopy: "Glow aagura center-ai select panni traditional symbolism-um gentle reflection-um explore pannunga. Indha extended 11-center map illustrative; chakra systems tradition-ku tradition maarum.",
  chakraModelNote: "Indha extended 11-center map educational illustration mattum. Chakra models-um interpretations-um traditions-la maaralaam.",
  chakraNamesLabel: "11 chakra centers-oda names",
  frontLabel: "Munpakkam",
  backLabel: "Pinpakkam",
  sceneLabel: "Amarndhirukkira person mela 11 chakra centers-ai kaattura interactive illustration",
  chakraSelectLabel: "Chakra center-ai select pannunga",
  selectedLabel: "Select panna center",
  locationLabel: "Model-la irukkira idam",
  meaningLabel: "Traditional symbolism",
  reflectionLabel: "Reflection",
  chakraLink: "Complete chakra guide-ai explore pannunga",
  stagesEyebrow: "Traditional three-stage framework",
  stagesTitle: "Moonu stages-la practice",
  stagesCopy: "Pranic Healing teachings-la sessions indha steps moolama common-aa describe pannuvaanga. Indha words tradition-ai explain pannudhu; medical process-o guaranteed outcome-o illa.",
  stages: [
    { title: "Scanning", copy: "Energy field-ai observe panni, focus panna vendiya areas-ai identify panna tradition-oda approach-ai practitioner use pannuvaar. Idhu energy interpretation; diagnosis illa." },
    { title: "Cleansing", copy: "Stagnant alladhu congested-aa irukkiradhu-nu feel pannura energy-ai clear alladhu release pannuradhu preparatory step-aa tradition describe pannudhu." },
    { title: "Energizing", copy: "Aduthu, session intention-um teachings-um padi selected areas-ku fresh prana direct pannuradhaa practice explain pannudhu." },
  ],
  intentionEyebrow: "Personal, medical illaadha intentions",
  intentionTitle: "Neenga edhai explore panna virumbureenga?",
  intentions: ["Relaxation", "Self-awareness", "Mindfulness", "Quiet reflection", "Spiritual exploration", "Konjam pause pannradhu"],
  sessionEyebrow: "Thoughtful, respectful experience",
  sessionTitle: "Session-la enna expect pannalaam?",
  sessionCopy: "Ovvoru session-um person-um different. Start panna munnaadi questions kekkalaam, comfortable-a irukkiradhai share pannalaam, boundaries agree pannalaam.",
  sessionSteps: [
    { title: "Before · comfortable-aa vaanga", copy: "Neenga edhai explore panna virumbureenga-nu share panni, approach-um session format-um pathi kelunga. Personal boundaries alladhu access needs irundhaalum sollalaam. Special belief alladhu expectation thevai illa." },
    { title: "During · unga pace-la participate pannunga", copy: "Nadakkira ovvoru step-aiyum practitioner explain pannalaam. Traditional Pranic Healing generally non-contact practice-aa describe pannuvaanga; session format-ai munnaadi confirm panni, uncomfortable-aa irundha sollunga." },
    { title: "After · reflect panna time edunga", copy: "Unga experience-ai notice panna quiet moment eduthu, follow-up questions kelunga. Prescribed response-o guaranteed result-o illa; thevai irundha regular healthcare-ai continue pannunga." },
  ],
  comparisonEyebrow: "Different paths, different traditions",
  comparisonTitle: "Idhu matra practices-oda eppadi different?",
  comparisonCopy: "Indha short descriptions general introduction mattum; strict definitions illa. Teacher-um tradition-um poruthu methods-um beliefs-um maaralaam.",
  comparisonLabel: "Five wellness practices-oda comparison",
  comparisonColumns: ["Practice", "Traditional focus", "Common format"],
  comparisons: [
    ["Pranic Healing", "Scanning, cleansing, energizing ullitta subtle energy concepts.", "Practitioner-guided complementary session; traditional-aa non-contact."],
    ["Reiki", "Universal life energy-nu common-aa describe pannura Japanese spiritual practice.", "Practitioner-guided session; light touch alladhu body-ku mela hands irukkalaam; approach maarum."],
    ["Meditation", "Attention, awareness alladhu contemplation-ai train pannuradhu.", "Silence, breath, phrase alladhu guided focus use pannura self-led practice."],
    ["Pranayama", "Breath-ai observe-um regulate-um pannura yogic practices.", "Mindful attention-oda practice pannura breathing techniques."],
    ["Yoga", "Movement, breath, meditation include panna koodiya broad practices.", "Class alladhu individual practice; styles-um physical demands-um maarum."],
  ],
  faqEyebrow: "Care-oda clear answers",
  faqTitle: "Adikkadi ketkappadum kelvigal",
  faqs: [
    { question: "Physical touch irukkuma?", answer: "Traditional Pranic Healing generally non-contact-aa describe pannuvaanga; practitioner body-ai suthi work pannuvaar. Session format-ai munnaadi confirm panni, unga personal boundaries-ai discuss pannunga." },
    { question: "Enna dress pannanum?", answer: "Comfortable-aana regular clothes podunga. Book pannuradhukku munnaadi setting pathi kelunga; traditional practice-la clothes change pannuradhu illa." },
    { question: "Religion alladhu belief follow pannanuma?", answer: "Practice-ai pathi therinjukka specific religious belief thevai illa. Idhoda language-ku spiritual roots irukku; unga comfort-ku yetha vishayangala mattum explore pannalaam." },
    { question: "Ethana sessions edukkanum?", answer: "Ellarukkum porundhura schedule-o guaranteed outcome-o illa. Session explore panna decide pannina, unga preference-ai practitioner-kitta discuss panni, ungalukku sari-nu thonuradhai decide pannunga." },
    { question: "Medical treatment-ku idhu replacement-aa?", answer: "Illa. Pranic Healing complementary wellness education-um practice-um. Idhu illness-ai diagnose, treat, cure pannaadhu; medical advice, diagnosis, treatment-ku replacement illa." },
  ],
  disclaimerTitle: "Wellness matrum medical care pathina note",
  disclaimerCopy: "Pranic Healing traditional energy concepts-la veroonriya complementary wellness practice. Idhu medical treatment illa; conditions-ai diagnose-o cure-o pannaadhu; professional medical advice, diagnosis, care-ku replacement illa. Health concerns irundha qualified healthcare professional-ai consult panni, avanga recommend pannura care-ai continue pannunga.",
  disclaimerLink: "Full wellness disclaimer-ai padiyunga",
  finalEyebrow: "Unga vazhi, unga pace-la",
  finalTitle: "Explore Your Wellness Journey",
  finalCopy: "Innum therinjukkanumo session pathi kekkanumo-na, ungalukku right-nu thonumbodhu next step edunga.",
  bookingLink: "Book a Session",
};

const hindi: PranicHealingCopy = {
  navLabel: "प्राणिक हीलिंग",
  heroEyebrow: "ऊर्जा-जागरूकता का एक विचारपूर्ण परिचय",
  heroTitle: "प्राणिक हीलिंग – ऊर्जा-जागरूकता की कला को जानें",
  heroCopy: "प्राण, ऊर्जा शरीर और सजग आत्मचिंतन की पारंपरिक अवधारणाओं को शांत, पूरक वेलनेस दृष्टिकोण से जानें।",
  heroImageAlt: "ध्यान में बैठा एक व्यक्ति, जिसके चारों ओर हल्की सुनहरी आभा है।",
  heroFooter: "पारंपरिक ऊर्जा अवधारणाओं को जिज्ञासा और संवेदनशीलता से समझें।",
  heroLink: "अनुभव को जानें",
  overviewEyebrow: "परंपरा में निहित अभ्यास",
  overviewTitle: "ऊर्जा-जागरूकता को सहजता से जानने का तरीका",
  overviewCopy: "प्राणिक हीलिंग एक पूरक अभ्यास है जो कई आध्यात्मिक परंपराओं में पाई जाने वाली सूक्ष्म ऊर्जा की अवधारणाओं से जुड़ा है। यह आत्मचिंतन और कल्याण के लिए एक रूपरेखा देता है—चिकित्सा मूल्यांकन या स्वास्थ्य सेवा का विकल्प नहीं।",
  pranaTitle: "प्राण का क्या अर्थ है?",
  pranaCopy: "प्राण संस्कृत का शब्द है, जिसका आम तौर पर अर्थ “जीवन शक्ति” या “जीवन ऊर्जा” होता है। योग और अन्य भारतीय परंपराओं में यह जीवन और जीवंतता से जुड़े सूक्ष्म सिद्धांत का वर्णन करता है। इसकी व्याख्याएँ अलग-अलग हैं; यह आधुनिक शरीर-विज्ञान में मापे जाने वाले पदार्थ जैसा नहीं है।",
  auraTitle: "आभा: ऊर्जा शरीर की एक अवधारणा",
  auraCopy: "ऊर्जा परंपराओं में आभा को शरीर के चारों ओर और भीतर मौजूद सूक्ष्म क्षेत्र के रूप में बताया जाता है। इसे उपस्थिति और ऊर्जा-जागरूकता पर विचार करने का तरीका माना जा सकता है, न कि ऐसी शारीरिक संरचना जिसे चिकित्सकीय रूप से जाँचा जा सके।",
  principlesNote: "ये विवरण पारंपरिक और आध्यात्मिक मॉडलों का परिचय देते हैं। ये स्थापित शारीरिक संरचनाएँ नहीं हैं और अलग-अलग परंपराओं में इनकी समझ भिन्न हो सकती है।",
  energyEyebrow: "ऊर्जा मॉडल को जानें",
  energyTitle: "आभा, ऊर्जा मार्ग और चक्र मानचित्र",
  energyCopy: "कई ऊर्जा परंपराएँ सूक्ष्म अनुभवों का वर्णन करने के लिए आभा, ऊर्जा मार्गों और चक्रों के मानचित्रों का उपयोग करती हैं। नीचे AuraLife का उदाहरणात्मक विस्तृत मॉडल देखें; इसमें साइट पर पहले से दिखाए गए ग्यारह केंद्र शामिल हैं।",
  auraModelTitle: "आभा",
  auraModelCopy: "सूक्ष्म क्षेत्र की एक पारंपरिक छवि, जो उपस्थिति, परिवेश और व्यक्तिगत आत्मचिंतन पर ध्यान देने का आमंत्रण देती है।",
  channelsTitle: "ऊर्जा मार्ग",
  channelsCopy: "कुछ योग परंपराओं में नाड़ियों को ऐसे मार्गों के रूप में बताया जाता है जिनसे प्राण का प्रवाह माना जाता है। ये पारंपरिक अवधारणाएँ हैं, नसें, रक्त-वाहिकाएँ या अन्य शारीरिक नलिकाएँ नहीं।",
  channels: [
    { name: "सुषुम्ना", copy: "योग मॉडलों में अक्सर केंद्रीय मार्ग के रूप में वर्णित, जिसे शरीर की मध्य रेखा से जोड़ा जाता है।" },
    { name: "इड़ा", copy: "एक पारंपरिक मार्ग, जिसे सामान्यतः केंद्रीय मार्ग के एक ओर दिखाया जाता है।" },
    { name: "पिंगला", copy: "एक पूरक मार्ग, जिसे सामान्यतः दूसरी ओर दिखाया जाता है।" },
  ],
  chakraEyebrow: "AuraLife का इंटरैक्टिव मॉडल",
  chakraTitle: "11 चक्रों से मिलें",
  chakraCopy: "किसी चमकते केंद्र को चुनकर उसका पारंपरिक प्रतीकात्मक अर्थ और एक सहज चिंतन जानें। ग्यारह केंद्रों का यह विस्तृत मानचित्र उदाहरणात्मक है; चक्र प्रणालियाँ परंपराओं के अनुसार बदलती हैं।",
  chakraModelNote: "ग्यारह केंद्रों का यह विस्तृत मानचित्र शैक्षिक चित्रण है। चक्र मॉडल और उनकी व्याख्याएँ परंपराओं के अनुसार अलग-अलग होती हैं।",
  chakraNamesLabel: "ग्यारह चक्र केंद्रों के नाम",
  frontLabel: "सामने",
  backLabel: "पीछे",
  sceneLabel: "बैठे हुए व्यक्ति पर ग्यारह चक्र केंद्रों का इंटरैक्टिव चित्रण",
  chakraSelectLabel: "एक चक्र केंद्र चुनें",
  selectedLabel: "चुना गया केंद्र",
  locationLabel: "मॉडल में स्थान",
  meaningLabel: "पारंपरिक प्रतीकात्मक अर्थ",
  reflectionLabel: "चिंतन",
  chakraLink: "चक्रों की पूरी मार्गदर्शिका देखें",
  stagesEyebrow: "परंपरा के तीन चरण",
  stagesTitle: "तीन चरणों में अभ्यास",
  stagesCopy: "प्राणिक हीलिंग की शिक्षाओं में सत्रों को अक्सर इन चरणों के माध्यम से समझाया जाता है। यह भाषा परंपरा का वर्णन करती है, चिकित्सा प्रक्रिया या निश्चित परिणाम का नहीं।",
  stages: [
    { title: "स्कैनिंग", copy: "प्रैक्टिशनर ऊर्जा क्षेत्र का अवलोकन करने और ध्यान देने योग्य हिस्सों की पहचान के लिए परंपरा की विधि अपनाता है। यह ऊर्जा संबंधी व्याख्या है, निदान नहीं।" },
    { title: "शुद्धिकरण", copy: "इस परंपरा में ठहरी या अवरुद्ध मानी गई ऊर्जा को साफ़ करना या मुक्त करना तैयारी के चरण के रूप में बताया जाता है।" },
    { title: "ऊर्जित करना", copy: "इसके बाद अभ्यास की शिक्षाओं और सत्र के उद्देश्य के अनुसार चुने हुए क्षेत्रों की ओर नया प्राण निर्देशित करने का वर्णन किया जाता है।" },
  ],
  intentionEyebrow: "व्यक्तिगत, गैर-चिकित्सकीय उद्देश्य",
  intentionTitle: "आप क्या जानना चाहेंगे?",
  intentions: ["आराम","आत्म-जागरूकता","सजगता","शांत आत्मचिंतन","आध्यात्मिक खोज","कुछ पल ठहरना"],
  sessionEyebrow: "सोच-समझकर, सम्मान के साथ अनुभव",
  sessionTitle: "सत्र में क्या अपेक्षा करें",
  sessionCopy: "हर व्यक्ति और सत्र अलग होता है। आप प्रश्न पूछ सकते हैं, सहज लगने वाली बातें साझा कर सकते हैं और शुरू करने से पहले अपनी सीमाएँ तय कर सकते हैं।",
  sessionSteps: [
    { title: "पहले · जैसे हैं वैसे आएँ", copy: "बताएँ कि आप क्या जानना चाहते हैं, प्रक्रिया और सत्र के प्रारूप के बारे में पूछें और अपनी सीमाएँ या पहुँच संबंधी ज़रूरतें साझा करें। किसी विशेष विश्वास या अपेक्षा की आवश्यकता नहीं है।" },
    { title: "दौरान · अपनी गति से भाग लें", copy: "प्रैक्टिशनर हर चरण को उसी समय समझा सकता है। पारंपरिक प्राणिक हीलिंग को आम तौर पर बिना शारीरिक संपर्क का अभ्यास बताया जाता है; प्रारूप की पुष्टि करें और असहज होने पर बताएं।" },
    { title: "बाद में · चिंतन के लिए समय दें", copy: "अपने अनुभव पर ध्यान देने के लिए शांत समय लें और आगे के प्रश्न पूछें। कोई निर्धारित प्रतिक्रिया या निश्चित परिणाम नहीं है; ज़रूरत के अनुसार सामान्य स्वास्थ्य देखभाल जारी रखें।" },
  ],
  comparisonEyebrow: "अलग रास्ते, अलग परंपराएँ",
  comparisonTitle: "यह अन्य अभ्यासों से कैसे अलग है?",
  comparisonCopy: "ये संक्षिप्त विवरण सामान्य परिचय हैं, कठोर परिभाषाएँ नहीं। शिक्षक और परंपरा के अनुसार तरीके और विश्वास अलग हो सकते हैं।",
  comparisonLabel: "पाँच वेलनेस अभ्यासों की तुलना",
  comparisonColumns: ["अभ्यास","पारंपरिक केंद्र-बिंदु","सामान्य रूप"],
  comparisons: [
    ["प्राणिक हीलिंग","सूक्ष्म ऊर्जा की अवधारणाएँ, जिनमें स्कैनिंग, शुद्धिकरण और ऊर्जित करना शामिल है।","प्रैक्टिशनर के मार्गदर्शन में पूरक सत्र; परंपरागत रूप से बिना शारीरिक संपर्क।"],
    ["रेकी","सार्वभौमिक जीवन ऊर्जा के रूप में वर्णित एक जापानी आध्यात्मिक अभ्यास।","प्रैक्टिशनर के मार्गदर्शन में सत्र; हल्का स्पर्श या शरीर के ऊपर हाथ रखना शामिल हो सकता है, तरीके अलग-अलग होते हैं।"],
    ["ध्यान","एकाग्रता, जागरूकता या मनन का अभ्यास।","स्वयं किया जाने वाला अभ्यास, जिसमें मौन, श्वास, कोई शब्द या निर्देशित ध्यान शामिल हो सकता है।"],
    ["प्राणायाम","श्वास को देखने और नियमित करने के योग अभ्यास।","सजग ध्यान के साथ किए जाने वाले श्वास अभ्यास।"],
    ["योग","अभ्यासों की एक विस्तृत परंपरा, जिसमें गति, श्वास और ध्यान शामिल हो सकते हैं।","कक्षा या व्यक्तिगत अभ्यास; शैलियाँ और शारीरिक आवश्यकताएँ अलग-अलग होती हैं।"],
  ],
  faqEyebrow: "संवेदनशीलता के साथ स्पष्ट उत्तर",
  faqTitle: "अक्सर पूछे जाने वाले प्रश्न",
  faqs: [
    { question: "क्या शारीरिक स्पर्श होगा?", answer: "पारंपरिक प्राणिक हीलिंग को आम तौर पर बिना संपर्क का अभ्यास बताया जाता है, जिसमें प्रैक्टिशनर शरीर के आसपास काम करता है। पहले से सत्र का प्रारूप तय करें और अपनी व्यक्तिगत सीमाओं पर चर्चा करें।" },
    { question: "मुझे क्या पहनना चाहिए?", answer: "आरामदायक रोज़मर्रा के कपड़े चुनें। बुकिंग से पहले स्थान के बारे में पूछ सकते हैं; पारंपरिक अभ्यास में कपड़े बदलना शामिल नहीं है।" },
    { question: "क्या किसी धर्म या विश्वास को मानना ज़रूरी है?", answer: "इस अभ्यास के बारे में जानने के लिए किसी विशेष धार्मिक विश्वास की आवश्यकता नहीं है। इसकी भाषा की आध्यात्मिक जड़ें हैं; आप प्रश्न पूछ सकते हैं या केवल वही बातें जान सकते हैं जो आपको उचित लगें।" },
    { question: "मुझे कितने सत्र लेने चाहिए?", answer: "सबके लिए एक जैसी समय-सारणी या निश्चित परिणाम नहीं है। यदि आप सत्र आज़माना चाहें, तो अपनी पसंद पर सीधे प्रैक्टिशनर से चर्चा करें और जो उचित लगे वही तय करें।" },
    { question: "क्या यह चिकित्सा उपचार का विकल्प हो सकता है?", answer: "नहीं। प्राणिक हीलिंग पूरक वेलनेस शिक्षा और अभ्यास है। यह बीमारी का निदान, उपचार या इलाज नहीं करता और चिकित्सा सलाह, निदान या उपचार का विकल्प नहीं होना चाहिए।" },
  ],
  disclaimerTitle: "वेलनेस और चिकित्सा देखभाल के बारे में सूचना",
  disclaimerCopy: "प्राणिक हीलिंग पारंपरिक ऊर्जा अवधारणाओं पर आधारित एक पूरक वेलनेस अभ्यास है। यह चिकित्सा उपचार नहीं है, स्थितियों का निदान या इलाज नहीं करता और पेशेवर चिकित्सा सलाह, निदान या देखभाल का विकल्प नहीं है। स्वास्थ्य संबंधी चिंता होने पर योग्य स्वास्थ्य सेवा पेशेवर से सलाह लें और उनकी सुझाई देखभाल जारी रखें।",
  disclaimerLink: "पूरा वेलनेस अस्वीकरण पढ़ें",
  finalEyebrow: "आपका रास्ता, आपकी गति",
  finalTitle: "अपनी वेलनेस यात्रा को जानें",
  finalCopy: "यदि आप और जानना या सत्र के बारे में पूछना चाहते हैं, तो जब उचित लगे तब अगला कदम उठाएँ।",
  bookingLink: "सत्र बुक करें",
};

export const pranicHealingCopy: Record<Language, PranicHealingCopy> = {
  en: english,
  ta: tamil,
  tx: tanglish,
  hi: hindi,
};
