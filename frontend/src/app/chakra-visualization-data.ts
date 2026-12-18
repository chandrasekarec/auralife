import type { Language } from "./i18n";

export type ChakraCenterId =
  | "earth-star"
  | "root"
  | "sacral"
  | "solar-plexus"
  | "heart"
  | "throat"
  | "third-eye"
  | "crown"
  | "soul-star"
  | "stellar-gateway"
  | "universal";

export type ChakraCenter = {
  id: ChakraCenterId;
  name: string;
  sanskritName: string;
  location: string;
  color: string;
  colorName: string;
  symbolicMeaning: string;
  wellnessReflection: string;
  y: number;
  petals: number;
  labelSide: "left" | "right";
};

type CenterText = Omit<ChakraCenter, "id" | "color" | "y" | "petals" | "labelSide">;

const chakraVisualizationEnglish = {
    front: "Front",
    back: "Back",
    sceneLabel: "Interactive chakra visualization of a seated meditation figure",
    location: "Location",
    sanskrit: "Sanskrit name",
    color: "Associated color",
    meaning: "Symbolic meaning",
    reflection: "Holistic wellness reflection",
    note: "This extended chakra map presents spiritual symbolism, not anatomy or medical science. Interpretations vary by tradition.",
    archiveTitle: "AuraLife chakra details",
    archiveHint: "Existing API-provided chakra descriptions are preserved here in their selected language.",
};

export const chakraVisualizationCopy = {
  en: chakraVisualizationEnglish,
  ta: {
    front: "முன்புறம்",
    back: "பின்புறம்",
    sceneLabel: "அமர்ந்த தியான உருவத்துடன் கூடிய ஊடாடும் சக்கரக் காட்சி",
    location: "அமைவிடம்",
    sanskrit: "சமஸ்கிருதப் பெயர்",
    color: "தொடர்புடைய நிறம்",
    meaning: "குறியீட்டு பொருள்",
    reflection: "முழுமையான நலவாழ்வு சிந்தனை",
    note: "இந்த விரிவாக்கப்பட்ட சக்கர வரைபடம் ஆன்மீக மரபுகளின் குறியீடுகளை மட்டும் காட்டுகிறது; இது உடற்கூறியல் அல்லது மருத்துவ அறிவியல் அல்ல. விளக்கங்கள் மரபுக்கு ஏற்ப மாறலாம்.",
    archiveTitle: "AuraLife சக்கர விவரங்கள்",
    archiveHint: "தற்போதைய API வழங்கும் சக்கர விளக்கங்கள் தேர்ந்தெடுத்த மொழியில் இங்கே பாதுகாக்கப்பட்டுள்ளன.",
  },
  tx: {
    front: "Munpakkam",
    back: "Pinpakkam",
    sceneLabel: "Amarndha dhiyana uruvathudan interactive chakra visualization",
    location: "Idam",
    sanskrit: "Sanskrit peyar",
    color: "Thodarbudaiya niram",
    meaning: "Kuriyitu porul",
    reflection: "Holistic wellness reflection",
    note: "Indha extended chakra map aanmeega marabugalin kuriyidugalai mattum kaattugiradhu; idhu anatomy-o medical science-o alla. Vilakkangal marabukku erpa maaralaam.",
    archiveTitle: "AuraLife chakra details",
    archiveHint: "Tharpozhudhu API vazhangum chakra vilakkangal therndhedutha mozhiyil inge paadhukaakkappattullana.",
  },
  hi: {
    front: "सामने",
    back: "पीछे",
    sceneLabel: "ध्यानमग्न बैठे व्यक्ति का इंटरैक्टिव चक्र चित्रण",
    location: "स्थान",
    sanskrit: "संस्कृत नाम",
    color: "संबंधित रंग",
    meaning: "प्रतीकात्मक अर्थ",
    reflection: "समग्र वेलनेस पर चिंतन",
    note: "यह विस्तृत चक्र मानचित्र आध्यात्मिक प्रतीकों को दर्शाता है, शरीर-रचना या चिकित्सा-विज्ञान को नहीं। परंपराओं के अनुसार व्याख्याएँ अलग-अलग होती हैं।",
    archiveTitle: "AuraLife चक्र विवरण",
    archiveHint: "API से मिले मौजूदा चक्र विवरण यहाँ चुनी गई भाषा में सुरक्षित रखे जाते हैं।",
  },
} satisfies Record<Language, {
  front: string;
  back: string;
  sceneLabel: string;
  location: string;
  sanskrit: string;
  color: string;
  meaning: string;
  reflection: string;
  note: string;
  archiveTitle: string;
  archiveHint: string;
}>;

const chakraGeometry: Array<Pick<ChakraCenter, "id" | "color" | "y" | "petals" | "labelSide">> = [
  { id: "universal", color: "#f6e8c1", y: 22, petals: 8, labelSide: "right" },
  { id: "stellar-gateway", color: "#e5d38d", y: 58, petals: 8, labelSide: "left" },
  { id: "soul-star", color: "#d982cb", y: 94, petals: 8, labelSide: "right" },
  { id: "crown", color: "#a77aeb", y: 132, petals: 8, labelSide: "left" },
  { id: "third-eye", color: "#707ee9", y: 174, petals: 8, labelSide: "right" },
  { id: "throat", color: "#54c1db", y: 228, petals: 8, labelSide: "left" },
  { id: "heart", color: "#50ca83", y: 294, petals: 8, labelSide: "right" },
  { id: "solar-plexus", color: "#edc64f", y: 360, petals: 8, labelSide: "left" },
  { id: "sacral", color: "#f28d45", y: 414, petals: 8, labelSide: "right" },
  { id: "root", color: "#df4e58", y: 465, petals: 8, labelSide: "left" },
  { id: "earth-star", color: "#b77c50", y: 668, petals: 8, labelSide: "right" },
];

const english: Record<ChakraCenterId, CenterText> = {
  "earth-star": {
    name: "Earth Star",
    sanskritName: "Vasundhara",
    location: "Below the feet",
    colorName: "Earth bronze",
    symbolicMeaning: "In some extended chakra maps, this point symbolizes grounding and connection with the Earth.",
    wellnessReflection: "A contemplative prompt to notice your surroundings, support, and sense of being present.",
  },
  root: {
    name: "Root",
    sanskritName: "Muladhara",
    location: "Base of the spine",
    colorName: "Crimson red",
    symbolicMeaning: "Traditionally associated with stability, safety, and grounding.",
    wellnessReflection: "A reflective focus on steadiness, belonging, and the routines that support everyday life.",
  },
  sacral: {
    name: "Sacral",
    sanskritName: "Svadhisthana",
    location: "Lower abdomen",
    colorName: "Saffron orange",
    symbolicMeaning: "Often associated with creativity, feeling, and the flow of experience.",
    wellnessReflection: "An invitation to reflect on emotional awareness and creative expression at your own pace.",
  },
  "solar-plexus": {
    name: "Solar Plexus",
    sanskritName: "Manipura",
    location: "Upper abdomen",
    colorName: "Golden yellow",
    symbolicMeaning: "Associated in many teachings with personal agency, confidence, and purposeful action.",
    wellnessReflection: "A prompt to consider your choices, boundaries, and goals without self-judgment.",
  },
  heart: {
    name: "Heart",
    sanskritName: "Anahata",
    location: "Center of the chest",
    colorName: "Emerald green",
    symbolicMeaning: "Often linked with compassion, connection, and openness.",
    wellnessReflection: "A gentle reflection on kindness, self-compassion, and the relationships that matter to you.",
  },
  throat: {
    name: "Throat",
    sanskritName: "Vishuddha",
    location: "Throat",
    colorName: "Sky blue",
    symbolicMeaning: "Traditionally associated with communication and authentic expression.",
    wellnessReflection: "A prompt to reflect on listening carefully and expressing your needs with care.",
  },
  "third-eye": {
    name: "Third Eye",
    sanskritName: "Ajna",
    location: "Between the eyebrows",
    colorName: "Indigo",
    symbolicMeaning: "Associated in meditative traditions with attention, insight, and inner observation.",
    wellnessReflection: "A quiet invitation to observe thoughts and seek clarity; this is symbolic, not a claim about perception.",
  },
  crown: {
    name: "Crown",
    sanskritName: "Sahasrara",
    location: "Top of the head",
    colorName: "Violet",
    symbolicMeaning: "Often associated with spiritual awareness and a sense of transcendence.",
    wellnessReflection: "A reflective focus on meaning, gratitude, and connection to something larger than oneself.",
  },
  "soul-star": {
    name: "Soul Star",
    sanskritName: "Vyapini",
    location: "Above the crown",
    colorName: "Rose magenta",
    symbolicMeaning: "A transpersonal center named in some extended chakra maps; its interpretation varies.",
    wellnessReflection: "A symbolic prompt for reflecting on personal values and a wider sense of connection.",
  },
  "stellar-gateway": {
    name: "Stellar Gateway",
    sanskritName: "No single Sanskrit name is standardized",
    location: "Above the Soul Star",
    colorName: "Pale gold",
    symbolicMeaning: "A higher center in some contemporary extended systems, associated symbolically with cosmic awareness.",
    wellnessReflection: "A metaphor for contemplating belonging beyond the individual self; traditions differ.",
  },
  universal: {
    name: "Universal Chakra",
    sanskritName: "No single Sanskrit name is standardized",
    location: "Highest point above the head",
    colorName: "Pearl white",
    symbolicMeaning: "A symbolic center for universal consciousness in some expanded chakra models.",
    wellnessReflection: "A contemplative metaphor for interconnection and meaning, not a medical concept.",
  },
};

const tamil: Record<ChakraCenterId, CenterText> = {
  "earth-star": {
    name: "பூமி நட்சத்திரம்",
    sanskritName: "வசுந்தரா (Vasundhara)",
    location: "பாதங்களுக்கு கீழே",
    colorName: "மண் வெண்கலம்",
    symbolicMeaning: "சில விரிவாக்கப்பட்ட சக்கர மரபுகளில், பூமியுடனான தொடர்பையும் நிலைத்த உணர்வையும் குறிக்கிறது.",
    wellnessReflection: "சுற்றுப்புறம், ஆதரவு, நிகழ்காலத்தில் இருப்பது ஆகியவற்றை கவனிக்க உதவும் சிந்தனைத் தூண்டல்.",
  },
  root: {
    name: "மூலாதாரம்",
    sanskritName: "மூலாதாரம் (Muladhara)",
    location: "முதுகுத்தண்டின் அடிப்பகுதி",
    colorName: "அடர் சிவப்பு",
    symbolicMeaning: "நிலைத்தன்மை, பாதுகாப்பு, அடித்தள உணர்வு ஆகியவற்றுடன் பாரம்பரியமாக தொடர்புபடுத்தப்படுகிறது.",
    wellnessReflection: "அன்றாட வாழ்க்கையில் நிலைத்த உணர்வு, சேர்ந்திருக்கும் உணர்வு, உதவும் பழக்கங்கள் குறித்து சிந்திக்கலாம்.",
  },
  sacral: {
    name: "ஸ்வாதிஷ்டானம்",
    sanskritName: "ஸ்வாதிஷ்டானம் (Svadhisthana)",
    location: "அடிவயிறு",
    colorName: "குங்குமப்பூ ஆரஞ்சு",
    symbolicMeaning: "படைப்பாற்றல், உணர்வுகள், அனுபவ ஓட்டம் ஆகியவற்றுடன் பல மரபுகளில் தொடர்புடையது.",
    wellnessReflection: "உணர்வுகளை அறிதல் மற்றும் படைப்பாற்றல் வெளிப்பாடு குறித்து உங்கள் வேகத்தில் சிந்திக்கலாம்.",
  },
  "solar-plexus": {
    name: "மணிபூரகம்",
    sanskritName: "மணிபூரகம் (Manipura)",
    location: "மேல் வயிற்றுப் பகுதி",
    colorName: "தங்க மஞ்சள்",
    symbolicMeaning: "தனிப்பட்ட செயல்திறன், தன்னம்பிக்கை, நோக்கமுள்ள செயல் ஆகியவற்றுடன் தொடர்புபடுத்தப்படுகிறது.",
    wellnessReflection: "தேர்வுகள், எல்லைகள், இலக்குகள் குறித்து சுயவிமர்சனமின்றி சிந்திக்க உதவும் குறிப்பு.",
  },
  heart: {
    name: "அனாஹதம்",
    sanskritName: "அனாஹதம் (Anahata)",
    location: "மார்பின் மையம்",
    colorName: "மரகதப் பச்சை",
    symbolicMeaning: "கருணை, தொடர்பு, திறந்த மனம் ஆகியவற்றுடன் பல மரபுகளில் இணைக்கப்படுகிறது.",
    wellnessReflection: "கருணை, சுய அன்பு, உங்களுக்கு முக்கியமான உறவுகள் குறித்து மென்மையாக சிந்திக்கலாம்.",
  },
  throat: {
    name: "விசுத்தி",
    sanskritName: "விசுத்தி (Vishuddha)",
    location: "தொண்டைப் பகுதி",
    colorName: "வான நீலம்",
    symbolicMeaning: "தொடர்பு மற்றும் உண்மையான வெளிப்பாட்டுடன் பாரம்பரியமாக தொடர்புடையது.",
    wellnessReflection: "கவனமாகக் கேட்பதும், உங்கள் தேவைகளை அக்கறையுடன் வெளிப்படுத்துவதும் குறித்து சிந்திக்கலாம்.",
  },
  "third-eye": {
    name: "ஆஜ்ஞா",
    sanskritName: "ஆஜ்ஞா (Ajna)",
    location: "புருவங்களுக்கு நடுவில்",
    colorName: "கருநீலம்",
    symbolicMeaning: "கவனம், உள்ளுணர்வு, உள்நோக்குப் பார்வை ஆகியவற்றுடன் தியான மரபுகளில் தொடர்புடையது.",
    wellnessReflection: "எண்ணங்களை அமைதியாக கவனித்து தெளிவைத் தேடும் சிந்தனை; இது குறியீட்டு விளக்கம் மட்டுமே.",
  },
  crown: {
    name: "சஹஸ்ராரம்",
    sanskritName: "சஹஸ்ராரம் (Sahasrara)",
    location: "தலையின் உச்சி",
    colorName: "ஊதா",
    symbolicMeaning: "ஆன்மீக விழிப்புணர்வு மற்றும் எல்லைகளைத் தாண்டிய உணர்வுடன் தொடர்புபடுத்தப்படுகிறது.",
    wellnessReflection: "வாழ்க்கையின் பொருள், நன்றியுணர்வு, தனிப்பட்ட எல்லைகளைத் தாண்டிய தொடர்பு குறித்து சிந்திக்கலாம்.",
  },
  "soul-star": {
    name: "ஆன்ம நட்சத்திரம்",
    sanskritName: "வியாபினி (Vyapini)",
    location: "சஹஸ்ராரத்திற்கு மேல்",
    colorName: "ரோஜா மெஜந்தா",
    symbolicMeaning: "சில விரிவாக்கப்பட்ட சக்கர வரைபடங்களில் குறிப்பிடப்படும் உயர்நிலை மையம்; விளக்கங்கள் மாறுபடும்.",
    wellnessReflection: "தனிப்பட்ட மதிப்புகள் மற்றும் விரிந்த தொடர்புணர்வு குறித்து சிந்திக்க உதவும் குறியீடு.",
  },
  "stellar-gateway": {
    name: "விண்மீன் நுழைவாயில்",
    sanskritName: "ஒரே நிலையான சமஸ்கிருதப் பெயர் இல்லை",
    location: "ஆன்ம நட்சத்திரத்திற்கு மேல்",
    colorName: "மென்மையான தங்கம்",
    symbolicMeaning: "சில சமகால விரிவாக்கப்பட்ட முறைகளில், பிரபஞ்ச விழிப்புணர்வைக் குறிக்கும் உயர்நிலை மையம்.",
    wellnessReflection: "தனிநபரைத் தாண்டிய சேர்ந்திருக்கும் உணர்வை சிந்திக்கும் உவமை; மரபுகள் வேறுபடும்.",
  },
  universal: {
    name: "பிரபஞ்ச சக்கரம்",
    sanskritName: "ஒரே நிலையான சமஸ்கிருதப் பெயர் இல்லை",
    location: "தலைக்கு மேலுள்ள மிக உயர்ந்த புள்ளி",
    colorName: "முத்து வெள்ளை",
    symbolicMeaning: "சில விரிவாக்கப்பட்ட சக்கர மாதிரிகளில், பிரபஞ்ச உணர்வுக்கான குறியீட்டு மையம்.",
    wellnessReflection: "ஒன்றோடொன்று தொடர்பு மற்றும் வாழ்க்கையின் பொருள் குறித்து சிந்திக்கும் உவமை; மருத்துவக் கருத்தல்ல.",
  },
};

const tanglish: Record<ChakraCenterId, CenterText> = {
  "earth-star": {
    name: "Boomi Natchathiram",
    sanskritName: "Vasundhara",
    location: "Paadhangalukku keezhe",
    colorName: "Mann venkalam",
    symbolicMeaning: "Sila extended chakra marabugalil, boomi-udan ulla thodarbu matrum grounding-ai kurikkiradhu.",
    wellnessReflection: "Sutru soozhal, aadharavu, indha nerathil iruppadhai gavanikka oru sindhanai thoondal.",
  },
  root: {
    name: "Muladhara · Root",
    sanskritName: "Muladhara",
    location: "Mudhugu thandhin adipagudhi",
    colorName: "Aazha sivappu",
    symbolicMeaning: "Nilai thanmai, paadhukaappu, grounding-udan paarambariyamaaga thodarbu paduthappadugiradhu.",
    wellnessReflection: "Daily vaazhkaiyil nilai thanmai, serndhirukkum unarvu, udhavum pazhakkangal patri sindhikka oru amaidhiyana gavanam.",
  },
  sacral: {
    name: "Svadhisthana · Sacral",
    sanskritName: "Svadhisthana",
    location: "Adiveitru pagudhi",
    colorName: "Kunguma orange",
    symbolicMeaning: "Padaippaatral, unarvugal, anubava ottam-udan pala marabugalil thodarbu kondadhu.",
    wellnessReflection: "Unarvugalai purindhukolludhal matrum padaippaatral velippaadu patri ungal vegathil sindhikka oru azhaippu.",
  },
  "solar-plexus": {
    name: "Manipura · Solar Plexus",
    sanskritName: "Manipura",
    location: "Mel vayitru pagudhi",
    colorName: "Thanga manjal",
    symbolicMeaning: "Thani naparin seyal, thannambikkai, nokkathudan seyalpadudhal-udan thodarbu paduthappadugiradhu.",
    wellnessReflection: "Ungal therivugal, ellai, ilakkugalai suyavimarsanam illaamal gavanikka oru kurippu.",
  },
  heart: {
    name: "Anahata · Heart",
    sanskritName: "Anahata",
    location: "Maarbin maiyam",
    colorName: "Maragatha pachai",
    symbolicMeaning: "Karunai, thodarbu, manam thirandhiruthal-udan pala marabugalil inaikkappadugiradhu.",
    wellnessReflection: "Anbu, self-compassion, mukkiyamaana uravugal patri menmaiyaaga sindhikka oru vaaippu.",
  },
  throat: {
    name: "Vishuddha · Throat",
    sanskritName: "Vishuddha",
    location: "Thondai pagudhi",
    colorName: "Vaan neelam",
    symbolicMeaning: "Thodarbu matrum unmaiyaana velippaadu-udan paarambariyamaaga thodarbu kondadhu.",
    wellnessReflection: "Gavanamaaga ketpadhu, ungal thevaigalai akkaraiyudan velippaduthuvadhu patri sindhikka oru kurippu.",
  },
  "third-eye": {
    name: "Ajna · Third Eye",
    sanskritName: "Ajna",
    location: "Puruvangalukku naduvil",
    colorName: "Indigo",
    symbolicMeaning: "Gavanam, ul paarvai, amaidhiyana gavanippu-udan dhiyana marabugalil thodarbu kondadhu.",
    wellnessReflection: "Ennangalai amaidhiyaaga gavanithu thelivai theda oru sindhanai; idhu kuriyitu vilakkam mattume.",
  },
  crown: {
    name: "Sahasrara · Crown",
    sanskritName: "Sahasrara",
    location: "Thalaiyin uchchi",
    colorName: "Oodha",
    symbolicMeaning: "Aanmeega vizhippunarvu matrum thanippatta ellaiyai thaandum unarvudan thodarbu paduthappadugiradhu.",
    wellnessReflection: "Vaazhvin porul, nandriyunarvu, periya thodarbu patri sindhikka oru amaidhiyana gavanam.",
  },
  "soul-star": {
    name: "Aathma Natchathiram",
    sanskritName: "Vyapini",
    location: "Sahasrara-vukku mele",
    colorName: "Rose magenta",
    symbolicMeaning: "Sila extended chakra maps-il sollappadum transpersonal maiyam; vilakkangal maarupadum.",
    wellnessReflection: "Thanippatta madhippugal matrum virindha thodarbu unarvu patri sindhikka oru kuriyitu.",
  },
  "stellar-gateway": {
    name: "Natchathira Vaasal",
    sanskritName: "Oru standard Sanskrit peyar nilai peravillai",
    location: "Aathma Natchathirathukku mele",
    colorName: "Menmaiyaana thangam",
    symbolicMeaning: "Sila samakaala extended muraiyil, cosmic awareness-ai kurikkum uyarnilai maiyam.",
    wellnessReflection: "Thani naparai thaandiya serndhirukkum unarvukku oru uvamai; marabugal maarum.",
  },
  universal: {
    name: "Universal Chakra",
    sanskritName: "Oru standard Sanskrit peyar nilai peravillai",
    location: "Thalaikku mele ulla miga uyarntha pulli",
    colorName: "Muthu vellai",
    symbolicMeaning: "Sila extended chakra models-il, universal consciousness-kkaana kuriyitu maiyam.",
    wellnessReflection: "Ondrodu ondru ulla thodarbu matrum vaazhvin porulai patri sindhikkum uvamai; medical concept alla.",
  },
};

const hindi: Record<ChakraCenterId, CenterText> = {
  "earth-star": {
    name: "पृथ्वी तारा",
    sanskritName: "वसुंधरा",
    location: "पैरों के नीचे",
    colorName: "मिट्टी जैसा कांस्य",
    symbolicMeaning: "कुछ विस्तृत चक्र मानचित्रों में यह बिंदु स्थिरता और पृथ्वी से जुड़ाव का प्रतीक है।",
    wellnessReflection: "अपने परिवेश, सहारे और वर्तमान में होने की अनुभूति पर ध्यान देने का चिंतन।",
  },
  root: {
    name: "मूलाधार",
    sanskritName: "मूलाधार",
    location: "रीढ़ का आधार",
    colorName: "गहरा लाल",
    symbolicMeaning: "परंपरागत रूप से स्थिरता, सुरक्षा और ज़मीन से जुड़े होने की भावना से संबंधित।",
    wellnessReflection: "दैनिक जीवन में स्थिरता, अपनत्व और सहायक दिनचर्या पर चिंतन।",
  },
  sacral: {
    name: "स्वाधिष्ठान",
    sanskritName: "स्वाधिष्ठान",
    location: "पेट का निचला हिस्सा",
    colorName: "केसरिया नारंगी",
    symbolicMeaning: "अक्सर रचनात्मकता, भावनाओं और अनुभवों के प्रवाह से जुड़ा माना जाता है।",
    wellnessReflection: "अपनी गति से भावनात्मक जागरूकता और रचनात्मक अभिव्यक्ति पर विचार करने का निमंत्रण।",
  },
  "solar-plexus": {
    name: "मणिपूर",
    sanskritName: "मणिपूर",
    location: "पेट का ऊपरी हिस्सा",
    colorName: "सुनहरा पीला",
    symbolicMeaning: "कई शिक्षाओं में व्यक्तिगत निर्णय-क्षमता, आत्मविश्वास और उद्देश्यपूर्ण कार्य से संबंधित।",
    wellnessReflection: "बिना स्वयं को आँके अपने विकल्पों, सीमाओं और लक्ष्यों पर विचार करने का संकेत।",
  },
  heart: {
    name: "अनाहत",
    sanskritName: "अनाहत",
    location: "छाती का मध्य भाग",
    colorName: "पन्ना हरा",
    symbolicMeaning: "अक्सर करुणा, जुड़ाव और खुलेपन से संबंधित।",
    wellnessReflection: "दयालुता, आत्म-करुणा और आपके लिए महत्वपूर्ण रिश्तों पर सहज चिंतन।",
  },
  throat: {
    name: "विशुद्ध",
    sanskritName: "विशुद्ध",
    location: "गला",
    colorName: "आसमानी नीला",
    symbolicMeaning: "परंपरागत रूप से संवाद और सच्ची अभिव्यक्ति से संबंधित।",
    wellnessReflection: "ध्यान से सुनने और अपनी ज़रूरतों को संवेदनशीलता से व्यक्त करने पर विचार।",
  },
  "third-eye": {
    name: "आज्ञा",
    sanskritName: "आज्ञा",
    location: "भौंहों के बीच",
    colorName: "नील",
    symbolicMeaning: "ध्यान-संबंधी परंपराओं में एकाग्रता, अंतर्दृष्टि और आत्म-अवलोकन से जुड़ा।",
    wellnessReflection: "विचारों को शांतिपूर्वक देखने और स्पष्टता पाने का निमंत्रण; यह प्रतीकात्मक है, अनुभूति का दावा नहीं।",
  },
  crown: {
    name: "सहस्रार",
    sanskritName: "सहस्रार",
    location: "सिर का शीर्ष",
    colorName: "बैंगनी",
    symbolicMeaning: "अक्सर आध्यात्मिक जागरूकता और सीमाओं से परे होने की अनुभूति से संबंधित।",
    wellnessReflection: "अर्थ, कृतज्ञता और स्वयं से बड़ी किसी चीज़ से जुड़ाव पर चिंतन।",
  },
  "soul-star": {
    name: "आत्म तारा",
    sanskritName: "व्यापिनी",
    location: "सहस्रार के ऊपर",
    colorName: "गुलाबी मैजेंटा",
    symbolicMeaning: "कुछ विस्तृत चक्र मानचित्रों में वर्णित एक व्यक्तिगत सीमाओं से परे केंद्र; इसकी व्याख्या अलग-अलग होती है।",
    wellnessReflection: "व्यक्तिगत मूल्यों और व्यापक जुड़ाव की भावना पर चिंतन का प्रतीकात्मक संकेत।",
  },
  "stellar-gateway": {
    name: "तारकीय द्वार",
    sanskritName: "कोई एक मानकीकृत संस्कृत नाम नहीं",
    location: "आत्म तारे के ऊपर",
    colorName: "हल्का सुनहरा",
    symbolicMeaning: "कुछ आधुनिक विस्तृत प्रणालियों में ब्रह्मांडीय जागरूकता से प्रतीकात्मक रूप से जुड़ा उच्च केंद्र।",
    wellnessReflection: "व्यक्तिगत पहचान से परे अपनत्व पर विचार करने का रूपक; परंपराएँ अलग-अलग हैं।",
  },
  universal: {
    name: "सार्वभौमिक चक्र",
    sanskritName: "कोई एक मानकीकृत संस्कृत नाम नहीं",
    location: "सिर के ऊपर सबसे ऊँचा बिंदु",
    colorName: "मोती जैसा सफ़ेद",
    symbolicMeaning: "कुछ विस्तृत चक्र मॉडलों में सार्वभौमिक चेतना का प्रतीकात्मक केंद्र।",
    wellnessReflection: "परस्पर जुड़ाव और जीवन के अर्थ पर चिंतन का रूपक; यह चिकित्सा अवधारणा नहीं है।",
  },
};

const localizedCenterText: Record<Language, Record<ChakraCenterId, CenterText>> = {
  en: english,
  ta: tamil,
  tx: tanglish,
  hi: hindi,
};

export function getChakraCenters(language: Language): ChakraCenter[] {
  return chakraGeometry.map((geometry) => ({
    ...geometry,
    ...localizedCenterText[language][geometry.id],
  }));
}
