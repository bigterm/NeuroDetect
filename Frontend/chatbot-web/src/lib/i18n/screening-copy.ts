import type { SupportedLanguage } from "@/types/conversation";

export interface ScreeningCopy {
  stepLabel: (current: number, total: number) => string;
  back: string;
  continueBtn: string;
  startBtn: string;
  startingBtn: string;
  modeEyebrow: string;
  modeTitle: string;
  modeSubtitle: string;
  modes: {
    TEXT_ONLY: { title: string; subtitle: string; bullets: string[] };
    TEXT_AND_AUDIO: { title: string; subtitle: string; bullets: string[] };
    AUDIO_ONLY: { title: string; subtitle: string; bullets: string[] };
  };
  langEyebrow: string;
  langTitle: string;
  langSubtitle: string;
  detailsEyebrow: string;
  detailsTitle: string;
  detailsSubtitle: string;
  childLabel: string;
  ageLabel: string;
  relationshipLabel: string;
  relationships: { value: string; label: string }[];
  consentEyebrow: string;
  consentTitle: string;
  consentSubtitle: string;
  nonDiagnosticNotice: string;
  audioConsentLabel: string;
  audioConsentDetail: string;
  childConsentVerified: string;
  childConsentMissing: string;
  completeConsentBtn: string;
  voice: {
    eyebrow: string;
    tapToStart: string;
    tapToStartHint: string;
    speaking: string;
    listening: string;
    listeningHint: string;
    doneSpeaking: string;
    transcribing: string;
    confirmTitle: string;
    confirmAndNext: string;
    tryAgain: string;
    submitting: string;
    replayQuestion: string;
    switchToText: string;
    showCaption: string;
    hideCaption: string;
    orTapOption: string;
    micErrorTitle: string;
    noSpeechDetected: string;
  };
  review: {
    title: string;
    subtitle: string;
    answeredCountLabel: (count: number) => string;
    submitToDoctor: string;
    submitting: string;
  };
}

const EN_COPY: ScreeningCopy = {
  stepLabel: (c, t) => `STEP 0${c} / 0${t}`,
  back: "← BACK",
  continueBtn: "CONTINUE →",
  startBtn: "START SCREENING →",
  startingBtn: "INITIALIZING…",
  modeEyebrow: "INTERACTION PREFERENCE",
  modeTitle: "How would you like to interact?",
  modeSubtitle: "Choose the screening mode that feels most comfortable for you.",
  modes: {
    TEXT_ONLY: {
      title: "Text Only",
      subtitle: "Quiet ChatGPT-style reading and one-tap option selection.",
      bullets: ["No microphone required", "Instant tap options", "Optional typed notes"],
    },
    TEXT_AND_AUDIO: {
      title: "Text + Audio",
      subtitle: "Read or listen to questions and reply by tap, text, or voice.",
      bullets: ["On-demand question audio", "Tap or speak answers", "Echo-safe local STT"],
    },
    AUDIO_ONLY: {
      title: "Audio Only",
      subtitle: "Hands-free ChatGPT Voice Mode — listen and speak naturally.",
      bullets: ["Auto-spoken questions", "Hands-free voice capture", "EN / हिन्दी / Hinglish"],
    },
  },
  langEyebrow: "LANGUAGE",
  langTitle: "Choose your preferred language",
  langSubtitle: "You can switch languages anytime during the screening.",
  detailsEyebrow: "CHILD & CAREGIVER DETAILS",
  detailsTitle: "Confirm child profile & respondent",
  detailsSubtitle: "Used to tailor age-appropriate developmental questions.",
  childLabel: "CHILD PROFILE",
  ageLabel: "CHILD AGE (CONFIRMED FROM PROFILE)",
  relationshipLabel: "YOUR RELATIONSHIP TO THE CHILD",
  relationships: [
    { value: "PARENT", label: "Parent (Mother / Father)" },
    { value: "CAREGIVER", label: "Primary Caregiver / Guardian" },
    { value: "FAMILY", label: "Close Family Member" },
  ],
  consentEyebrow: "CONSENT & PRIVACY",
  consentTitle: "Review notice before starting",
  consentSubtitle: "Your responses are encrypted and shared only with your assigned clinician.",
  nonDiagnosticNotice:
    "This adaptive screening assists clinical evaluation and does not provide an autonomous medical diagnosis. A licensed doctor reviews every submitted assessment.",
  audioConsentLabel: "I permit temporary local microphone and speech processing for this screening.",
  audioConsentDetail:
    "All speech recognition (Whisper) and audio synthesis run 100% locally on this server — audio is never sent to external cloud APIs.",
  childConsentVerified: "Active screening consent verified for this child profile.",
  childConsentMissing: "Formal child screening consent is required before starting.",
  completeConsentBtn: "COMPLETE CHILD CONSENT →",
  voice: {
    eyebrow: "HANDS-FREE VOICE SCREENING",
    tapToStart: "TAP TO BEGIN VOICE SESSION",
    tapToStartHint: "Unlocks speaker and microphone for hands-free English, Hindi, or Hinglish.",
    speaking: "SPEAKING QUESTION…",
    listening: "LISTENING TO YOUR ANSWER…",
    listeningHint: "Speak clearly — recording stops automatically when you pause, or tap below.",
    doneSpeaking: "DONE SPEAKING",
    transcribing: "TRANSCRIBING LOCALLY…",
    confirmTitle: "HEARD YOUR RESPONSE",
    confirmAndNext: "CONFIRM & NEXT →",
    tryAgain: "RECORD AGAIN",
    submitting: "SAVING ANSWER…",
    replayQuestion: "REPLAY",
    switchToText: "SWITCH TO TEXT",
    showCaption: "SHOW QUESTION TEXT",
    hideCaption: "HIDE TEXT",
    orTapOption: "OR TAP AN OPTION DIRECTLY",
    micErrorTitle: "Microphone unavailable",
    noSpeechDetected: "No clear speech was detected. Tap Try Again or select an option below.",
  },
  review: {
    title: "REVIEW & SUBMIT TO CLINICIAN",
    subtitle: "Your adaptive screening is complete. Review your recorded responses before submitting.",
    answeredCountLabel: (n) => `${n} CONFIRMED RESPONSES`,
    submitToDoctor: "SUBMIT SCREENING TO DOCTOR →",
    submitting: "SUBMITTING…",
  },
};

const HI_COPY: ScreeningCopy = {
  stepLabel: (c, t) => `चरण 0${c} / 0${t}`,
  back: "← पीछे",
  continueBtn: "आगे बढ़ें →",
  startBtn: "स्क्रीनिंग शुरू करें →",
  startingBtn: "शुरू हो रहा है…",
  modeEyebrow: "बातचीत का तरीका",
  modeTitle: "आप कैसे जवाब देना चाहेंगे?",
  modeSubtitle: "अपने लिए सबसे आसान तरीका चुनें।",
  modes: {
    TEXT_ONLY: {
      title: "केवल टेक्स्ट (Text Only)",
      subtitle: "सवाल पढ़ें और एक क्लिक में विकल्प चुनें।",
      bullets: ["माइक की ज़रूरत नहीं", "आसान विकल्प बटन", "शांत अनुभव"],
    },
    TEXT_AND_AUDIO: {
      title: "टेक्स्ट + आवाज़ (Text + Audio)",
      subtitle: "सवाल पढ़ें या सुनें और क्लिक या बोलकर जवाब दें।",
      bullets: ["सवाल सुनने की सुविधा", "क्लिक या आवाज़ से जवाब", "लोकल सुरक्षित प्रोसेसिंग"],
    },
    AUDIO_ONLY: {
      title: "केवल आवाज़ (Audio Only)",
      subtitle: "हैंड्स-फ़्री वॉइस मोड — सिस्टम सवाल बोलेगा और आप बोलकर जवाब दें।",
      bullets: ["अपने आप सवाल सुनाई देगा", "बोलकर जवाब दें", "हिन्दी / English / Hinglish"],
    },
  },
  langEyebrow: "भाषा चुनें",
  langTitle: "अपनी पसंदीदा भाषा चुनें",
  langSubtitle: "आप स्क्रीनिंग के दौरान कभी भी भाषा बदल सकते हैं।",
  detailsEyebrow: "बच्चे और अभिभावक की जानकारी",
  detailsTitle: "बच्चे की प्रोफ़ाइल और उम्र की पुष्टि करें",
  detailsSubtitle: "इससे बच्चे की उम्र के अनुसार सही सवाल पूछे जाएंगे।",
  childLabel: "बच्चे की प्रोफ़ाइल",
  ageLabel: "बच्चे की उम्र",
  relationshipLabel: "बच्चे से आपका रिश्ता",
  relationships: [
    { value: "PARENT", label: "माता / पिता (Parent)" },
    { value: "CAREGIVER", label: "अभिभावक / देखभालकर्ता (Caregiver)" },
    { value: "FAMILY", label: "परिवार के सदस्य (Family)" },
  ],
  consentEyebrow: "सहमति और गोपनीयता",
  consentTitle: "शुरू करने से पहले सूचना पढ़ें",
  consentSubtitle: "आपके जवाब सुरक्षित हैं और केवल आपके डॉक्टर के साथ साझा किए जाएंगे।",
  nonDiagnosticNotice:
    "यह स्क्रीनिंग डॉक्टर की सहायता के लिए है और स्वयं चिकित्सा निदान (diagnosis) नहीं देती। हर रिपोर्ट की जांच एक प्रमाणित डॉक्टर करते हैं।",
  audioConsentLabel: "मैं इस स्क्रीनिंग के लिए लोकल माइक्रोफ़ोन और आवाज़ प्रोसेसिंग की अनुमति देता/देती हूँ।",
  audioConsentDetail:
    "आवाज़ की पहचान (Whisper) और बोलने की प्रक्रिया 100% लोकल सर्वर पर चलती है — ऑडियो बाहर नहीं भेजा जाता।",
  childConsentVerified: "इस बच्चे के लिए स्क्रीनिंग सहमति सत्यापित है।",
  childConsentMissing: "शुरू करने से पहले बच्चे की स्क्रीनिंग सहमति आवश्यक है।",
  completeConsentBtn: "सहमति पूरी करें →",
  voice: {
    eyebrow: "हैंड्स-फ़्री वॉइस स्क्रीनिंग",
    tapToStart: "वॉइस सेशन शुरू करने के लिए टैप करें",
    tapToStartHint: "सवाल सुनने और बोलकर जवाब देने के लिए स्पीकर व माइक चालू करें।",
    speaking: "सवाल बोला जा रहा है…",
    listening: "आपका जवाब सुना जा रहा है…",
    listeningHint: "साफ़ बोलें — रुकने पर रिकॉर्डिंग अपने आप बंद होगी, या नीचे टैप करें।",
    doneSpeaking: "बोलना पूरा हुआ",
    transcribing: "जवाब समझा जा रहा है…",
    confirmTitle: "आपका सुना गया जवाब",
    confirmAndNext: "पुष्टि करें और आगे बढ़ें →",
    tryAgain: "फिर से बोलें",
    submitting: "जवाब सेव हो रहा है…",
    replayQuestion: "फिर सुनें",
    switchToText: "टेक्स्ट पर जाएँ",
    showCaption: "सवाल लिखा देखें",
    hideCaption: "टेक्स्ट छिपाएँ",
    orTapOption: "या नीचे से सीधे विकल्प चुनें",
    micErrorTitle: "माइक्रोफ़ोन उपलब्ध नहीं",
    noSpeechDetected: "साफ़ आवाज़ नहीं सुनाई दी। फिर से बोलें या नीचे विकल्प चुनें।",
  },
  review: {
    title: "समीक्षा करें और डॉक्टर को भेजें",
    subtitle: "आपकी स्क्रीनिंग पूरी हो गई है। सबमिट करने से पहले अपने जवाब देख लें।",
    answeredCountLabel: (n) => `${n} जवाब दर्ज किए गए`,
    submitToDoctor: "डॉक्टर को स्क्रीनिंग सबमिट करें →",
    submitting: "सबमिट हो रहा है…",
  },
};

const HINGLISH_COPY: ScreeningCopy = {
  stepLabel: (c, t) => `STEP 0${c} / 0${t}`,
  back: "← PEECHE",
  continueBtn: "AAGE BADHEIN →",
  startBtn: "SCREENING SHURU KAREIN →",
  startingBtn: "SHURU HO RAHA HAI…",
  modeEyebrow: "INTERACTION MODE",
  modeTitle: "Aap kaise interact karna chahenge?",
  modeSubtitle: "Apne liye sabse aasaan option chunein.",
  modes: {
    TEXT_ONLY: {
      title: "Text Only",
      subtitle: "Sawaal padhein aur ek tap mein option select karein.",
      bullets: ["Mic ki zaroorat nahi", "Fast one-tap options", "Simple chat flow"],
    },
    TEXT_AND_AUDIO: {
      title: "Text + Audio",
      subtitle: "Sawaal padhein ya sunein, aur tap ya bolkar jawab dein.",
      bullets: ["Question audio sun sakte hain", "Tap ya voice se answer", "Local secure STT"],
    },
    AUDIO_ONLY: {
      title: "Audio Only",
      subtitle: "Hands-free Voice Mode — system sawaal bolega aur aap bolkar jawab dein.",
      bullets: ["Auto-spoken questions", "Hands-free voice reply", "EN / हिन्दी / Hinglish"],
    },
  },
  langEyebrow: "LANGUAGE",
  langTitle: "Apni preferred language chunein",
  langSubtitle: "Screening ke dauraan aap kabhi bhi language badal sakte hain.",
  detailsEyebrow: "CHILD & CAREGIVER DETAILS",
  detailsTitle: "Bachche ki profile aur details confirm karein",
  detailsSubtitle: "Isse bachche ki umr ke hisaab se sahi sawaal pooche jayenge.",
  childLabel: "BACHCHE KI PROFILE",
  ageLabel: "BACHCHE KI UMR",
  relationshipLabel: "BACHCHE SE AAPKA RISHTA",
  relationships: [
    { value: "PARENT", label: "Parent (Mummy / Papa)" },
    { value: "CAREGIVER", label: "Primary Caregiver / Guardian" },
    { value: "FAMILY", label: "Family Member" },
  ],
  consentEyebrow: "CONSENT & PRIVACY",
  consentTitle: "Shuru karne se pehle notice padhein",
  consentSubtitle: "Aapke jawab safe hain aur sirf aapke assigned doctor ko dikhenge.",
  nonDiagnosticNotice:
    "Yeh screening doctor ki madad ke liye hai aur khud medical diagnosis nahi deti. Har submitted assessment ek licensed doctor review karte hain.",
  audioConsentLabel: "Main is screening ke liye local microphone aur audio processing ki permission deta/deti hoon.",
  audioConsentDetail:
    "Voice recognition (Whisper) aur speech 100% local server par chalta hai — audio bahar cloud par nahi jata.",
  childConsentVerified: "Is bachche ke liye screening consent verified hai.",
  childConsentMissing: "Shuru karne se pehle child screening consent zaroori hai.",
  completeConsentBtn: "CONSENT POORA KAREIN →",
  voice: {
    eyebrow: "HANDS-FREE VOICE SCREENING",
    tapToStart: "VOICE SESSION SHURU KARNE KE LIYE TAP KAREIN",
    tapToStartHint: "Speaker aur mic unlock karein — hands-free English, Hindi ya Hinglish ke liye.",
    speaking: "SAWAAL BOLA JA RAHA HAI…",
    listening: "AAPKA JAWAB SUNA JA RAHA HAI…",
    listeningHint: "Saaf bolein — rukne par recording apne aap band hogi, ya neeche tap karein.",
    doneSpeaking: "BOLNA POORA HUA",
    transcribing: "JAWAB SAMJHA JA RAHA HAI…",
    confirmTitle: "AAPKA SUNA GAYA JAWAB",
    confirmAndNext: "CONFIRM & NEXT →",
    tryAgain: "PHIR SE BOLEIN",
    submitting: "ANSWER SAVE HO RAHA HAI…",
    replayQuestion: "PHIR SUNEIN",
    switchToText: "TEXT PAR JAYEIN",
    showCaption: "SAWAAL PADHEIN",
    hideCaption: "TEXT CHHUPAYEIN",
    orTapOption: "YA NEECHE SE OPTION SELECT KAREIN",
    micErrorTitle: "Microphone available nahi hai",
    noSpeechDetected: "Saaf aawaz nahi sunai di. Phir se bolein ya neeche option chunein.",
  },
  review: {
    title: "REVIEW AUR DOCTOR KO SUBMIT KAREIN",
    subtitle: "Aapki adaptive screening poori ho gayi hai. Submit karne se pehle apne jawab dekh lein.",
    answeredCountLabel: (n) => `${n} CONFIRMED JAWAB`,
    submitToDoctor: "DOCTOR KO SUBMIT KAREIN →",
    submitting: "SUBMIT HO RAHA HAI…",
  },
};

export function getScreeningCopy(language: string | null | undefined): ScreeningCopy {
  if (language === "hi") return HI_COPY;
  if (language === "hi-Latn") return HINGLISH_COPY;
  return EN_COPY;
}
