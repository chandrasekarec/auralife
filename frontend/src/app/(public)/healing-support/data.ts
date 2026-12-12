export type HealingSupportCategorySlug =
  | "physical-wellbeing"
  | "psychological-wellbeing"
  | "mental-wellbeing"
  | "relationship-family"
  | "spiritual-wellbeing";

export type HealingSupportType = {
  title: string;
  intro: string;
  concerns: string[];
};

export type HealingSupportCategory = {
  slug: HealingSupportCategorySlug;
  title: string;
  shortDescription: string;
  heroTitle: string;
  heroDescription: string;
  introduction: string;
  offering: string;
  expectation: string;
  image: string;
  imageAlt: string;
  supportTypes: HealingSupportType[];
};

function support(title: string, intro: string, concerns: string[]): HealingSupportType {
  return { title, intro, concerns };
}

export const healingSupportCategories: HealingSupportCategory[] = [
  {
    slug: "physical-wellbeing",
    title: "Physical Wellbeing",
    shortDescription: "Body comfort and general physical wellness.",
    heroTitle: "Gentle support for everyday physical wellbeing",
    heroDescription: "Explore complementary energy wellness support for comfort, relaxation, mobility and vitality.",
    introduction: "Physical wellbeing is about feeling more at ease in your body and supporting your daily rhythm. AuraLife sessions offer a calm, respectful complement to your existing healthcare and self-care routine.",
    offering: "A practitioner listens to your priorities, offers gentle complementary energy support, and adapts the session to your comfort and pace.",
    expectation: "You may feel relaxed, settled or more aware of your body. Experiences vary, and the session is not a substitute for medical assessment or treatment.",
    image: "/images/physical-wellbeing-new.avif",
    imageAlt: "Physical wellbeing support",
    supportTypes: [
      support("Whole Body Wellness", "A balanced, whole-person approach for people seeking greater ease and everyday wellbeing.", ["General tiredness", "Feeling out of balance", "Need for calm restorative support"]),
      support("Head, Neck & Shoulder Comfort", "Gentle support for the areas that often carry tension from long days, screens and stress.", ["Head and neck tension", "Shoulder tightness", "Unwinding after prolonged sitting"]),
      support("Chest & Respiratory Wellness", "A calming session focused on ease, breath awareness and a sense of spaciousness.", ["Breathing-related tension", "Feeling constricted", "A desire for calm and relaxation"]),
      support("Digestive Wellness", "Complementary support that encourages relaxation around digestion and everyday nourishment.", ["Digestive discomfort", "Stress around meals", "A desire for a settled abdominal rhythm"]),
      support("Back, Spine & Joint Comfort", "Supportive attention for areas that may feel tense, stiff or overworked.", ["Back or spine tension", "Joint stiffness", "Comfort after physical strain"]),
      support("Limbs & Mobility", "A gentle session for awareness, ease and confidence in everyday movement.", ["Arm or leg tension", "Restricted movement", "Feeling less grounded in mobility"]),
      support("Sleep & Relaxation", "A quiet, soothing approach to unwind the body and prepare for restorative rest.", ["Difficulty switching off", "Restless evenings", "A need for deeper relaxation"]),
      support("Energy & Vitality", "A refreshing session focused on steadiness, alertness and your natural daily energy.", ["Low vitality", "Feeling depleted", "A desire for a renewed sense of energy"]),
    ],
  },
  {
    slug: "psychological-wellbeing",
    title: "Psychological Wellbeing",
    shortDescription: "Emotional balance and relaxation.",
    heroTitle: "Space to settle, release and restore emotional balance",
    heroDescription: "Explore complementary support for stress, emotions, confidence and a calmer inner rhythm.",
    introduction: "Psychological wellbeing includes the emotional patterns that shape how we respond to everyday life. Sessions provide quiet, compassionate support for reflection and relaxation alongside professional care where needed.",
    offering: "The practitioner creates a calm, non-judgmental space, listens to your concerns and offers gentle energy wellness support aligned with your comfort.",
    expectation: "You may feel calmer, lighter or more aware of your emotions. Responses differ, and sessions do not replace counselling or mental health care.",
    image: "/images/psychological-wellbeing.jpg",
    imageAlt: "Psychological wellbeing support",
    supportTypes: [
      support("Stress & Tension Relief", "A calming session designed to help you pause, soften and release accumulated everyday tension.", ["Work or study pressure", "Feeling constantly on edge", "Difficulty unwinding"]),
      support("Emotional Balance", "Support for noticing emotions with steadiness and responding with greater inner balance.", ["Mood fluctuations", "Feeling emotionally overloaded", "A desire for steadiness"]),
      support("Anxiety & Worry Management", "A gentle, grounding approach for moments when worry feels repetitive or difficult to settle.", ["Persistent worry", "Uncertainty and rumination", "A sense of inner restlessness"]),
      support("Self-Confidence & Self-Esteem", "Compassionate support to reconnect with your strengths and speak to yourself with more kindness.", ["Self-doubt", "Fear of judgement", "A desire for stronger self-belief"]),
      support("Emotional Release & Inner Peace", "A quiet session for processing feelings gently and making room for inner peace.", ["Held-in emotions", "A need to let go", "Feeling emotionally heavy"]),
      support("Mental Clarity & Focus", "Support for a clearer mind when emotional noise makes it difficult to concentrate.", ["Mental fog", "Scattered attention", "Feeling overwhelmed by choices"]),
      support("Positive Mindset & Motivation", "A supportive space to reconnect with hope, intention and a constructive outlook.", ["Low motivation", "A discouraging mindset", "Difficulty beginning a new chapter"]),
      support("Emotional Relaxation & Sleep", "A soothing session that encourages emotional unwinding and a more settled evening rhythm.", ["Emotional restlessness", "Trouble relaxing before sleep", "Repetitive thoughts at night"]),
    ],
  },
  {
    slug: "mental-wellbeing",
    title: "Mental Wellbeing",
    shortDescription: "Mental clarity, focus and mindfulness.",
    heroTitle: "Create clarity and steadiness for a focused mind",
    heroDescription: "Explore complementary support for concentration, learning, creativity and thoughtful decision making.",
    introduction: "Mental wellbeing supports clear attention, balanced thinking and the ability to engage with daily tasks. AuraLife sessions encourage calm awareness and can complement study, work and other wellbeing practices.",
    offering: "The practitioner uses quiet conversation and gentle complementary energy support to help you settle, refocus and approach your priorities with greater ease.",
    expectation: "You may feel more settled or attentive after a session. Results vary, and the support is not intended to diagnose or treat cognitive or mental health conditions.",
    image: "/images/mental-wellbeing.avif",
    imageAlt: "Mental wellbeing support",
    supportTypes: [
      support("Mental Clarity", "A clear, grounded session for reducing mental noise and reconnecting with what matters.", ["Confusion", "Too many competing thoughts", "Difficulty seeing priorities"]),
      support("Focus & Concentration", "Support for sustained attention during work, study or other demanding activities.", ["Distractibility", "Short attention span", "Difficulty staying with a task"]),
      support("Memory & Learning", "A gentle approach to support alertness and a receptive state for learning.", ["Forgetfulness", "Information overload", "A desire for easier recall"]),
      support("Positive Thinking", "Compassionate support for noticing unhelpful thought loops and choosing a more constructive perspective.", ["Negative assumptions", "Harsh self-talk", "A discouraging outlook"]),
      support("Decision Making", "A calm session to help you step back, notice your options and consider choices with less pressure.", ["Indecision", "Fear of making mistakes", "Conflicting priorities"]),
      support("Overthinking & Thought Management", "Support for slowing repetitive thoughts and creating a little more space between thoughts and reactions.", ["Rumination", "Replaying conversations", "Difficulty switching off"]),
      support("Creativity & Imagination", "An open, relaxed session that encourages fresh ideas and imaginative exploration.", ["Creative blocks", "Limited inspiration", "A desire for playful thinking"]),
      support("Productivity & Mental Performance", "A focused session for sustainable energy, organization and clear action.", ["Task overwhelm", "Procrastination", "A desire for more effective routines"]),
    ],
  },
  {
    slug: "relationship-family",
    title: "Relationship & Family",
    shortDescription: "Relationships, connection and family harmony.",
    heroTitle: "Nurture connection, understanding and family harmony",
    heroDescription: "Explore complementary support for communication, relationships, forgiveness and shared wellbeing.",
    introduction: "Relationships shape our sense of belonging and emotional wellbeing. Sessions offer a reflective, compassionate setting to explore patterns and encourage greater understanding without taking sides.",
    offering: "The practitioner listens respectfully, helps you clarify your intentions and offers gentle complementary energy support for connection and emotional steadiness.",
    expectation: "You may leave with a calmer perspective or a clearer intention for communication. Sessions do not provide counselling or replace professional relationship support.",
    image: "/images/relationship-family.jpg",
    imageAlt: "Relationship and family wellbeing support",
    supportTypes: [
      support("Family Harmony", "A supportive session for easing tension and fostering a more peaceful family atmosphere.", ["Family tension", "Unspoken strain", "A desire for more harmony"]),
      support("Marriage & Couple Relationship", "A calm, non-judgmental space to reflect on connection, communication and mutual understanding.", ["Recurring disagreements", "Feeling disconnected", "A desire to rebuild warmth"]),
      support("Parent & Child Relationship", "Support for greater patience, empathy and understanding across generations.", ["Communication gaps", "Parenting stress", "A desire for closer connection"]),
      support("Communication & Understanding", "A reflective session focused on listening, clarity and thoughtful expression.", ["Misunderstandings", "Difficulty expressing needs", "Feeling unheard"]),
      support("Conflict Resolution & Harmony", "Gentle support for settling emotionally and approaching conflict with a calmer perspective.", ["Ongoing disputes", "Strong emotional reactions", "A desire for respectful resolution"]),
      support("Friendship & Social Relationships", "Support for confidence, trust and ease in friendships and wider social connections.", ["Social tension", "Feeling isolated", "Difficulty maintaining boundaries"]),
      support("Forgiveness & Letting Go", "A compassionate session for releasing resentment and making space for personal peace.", ["Lingering hurt", "Difficulty forgiving", "Replaying past conflict"]),
      support("Extended Family Relationships", "Support for navigating family expectations, boundaries and long-standing patterns.", ["Extended-family pressure", "Boundary difficulties", "A desire for respectful distance"]),
    ],
  },
  {
    slug: "spiritual-wellbeing",
    title: "Spiritual Wellbeing",
    shortDescription: "Inner peace, meditation and spiritual growth.",
    heroTitle: "Return to inner peace and spiritual awareness",
    heroDescription: "Explore complementary support for meditation, gratitude, purpose and a deeper sense of connection.",
    introduction: "Spiritual wellbeing invites reflection, gratitude and a sense of connection beyond the demands of everyday life. Sessions are inclusive and respect each person’s beliefs, practices and pace.",
    offering: "The practitioner offers quiet, respectful energy wellness support and may incorporate simple breathing or mindfulness guidance when appropriate.",
    expectation: "You may experience calm, stillness or a renewed sense of purpose. Experiences are personal and vary, and no particular spiritual outcome is promised.",
    image: "/images/spiritual-wellbeing.jpg",
    imageAlt: "Spiritual wellbeing support",
    supportTypes: [
      support("Inner Peace & Harmony", "A quiet session for settling the mind and reconnecting with a sense of inner harmony.", ["Restlessness", "Feeling unsettled", "A desire for calm"]),
      support("Spiritual Growth", "Support for deepening self-awareness and exploring your spiritual path with patience.", ["A sense of stagnation", "Seeking deeper meaning", "A desire for steady growth"]),
      support("Meditation & Mindfulness", "A gentle introduction to presence, breath awareness and a more attentive way of being.", ["Difficulty meditating", "A busy mind", "A desire for consistent practice"]),
      support("Chakra & Energy Awareness", "An educational, reflective session for learning about energy concepts and your own inner awareness.", ["Curiosity about chakras", "Feeling disconnected from the body", "A desire for energetic self-awareness"]),
      support("Prayer & Devotional Practice", "Respectful support for strengthening a personal practice of prayer, devotion or sacred reflection.", ["A desire for deeper devotion", "Difficulty maintaining practice", "Seeking a quiet place for reflection"]),
      support("Higher Awareness & Consciousness", "A contemplative session for noticing broader perspectives and cultivating mindful awareness.", ["Feeling narrowly focused", "A desire for expanded awareness", "Seeking a deeper sense of connection"]),
      support("Gratitude & Compassion", "Support for recognizing daily blessings and responding to yourself and others with compassion.", ["A sense of scarcity", "Difficulty appreciating progress", "A desire for a kinder outlook"]),
      support("Life Purpose & Spiritual Fulfilment", "A reflective session for considering values, meaning and the direction of your life.", ["Feeling uncertain about purpose", "A sense of disconnection", "A desire for meaningful direction"]),
    ],
  },
];

export function getHealingSupportCategory(slug: string): HealingSupportCategory | undefined {
  return healingSupportCategories.find((category) => category.slug === slug);
}
