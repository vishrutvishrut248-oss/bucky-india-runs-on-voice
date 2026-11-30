"""What gets spoken in the wake-word experiment (shared by make_kws_speech.py and kws_experiment.py).

Names are spoken in their Devanagari spelling, so the voices say them the way an Indian speaker would."""

# roman spelling -> Devanagari spelling used to speak it
NAMES = {
    "Bucky": "बकी", "Zoro": "ज़ोरो", "Koko": "कोको", "Chiku": "चीकू",                      # the four presets
    "Tommy": "टॉमी", "Simba": "सिम्बा", "Rocky": "रॉकी", "Sheru": "शेरू", "Raju": "राजू",   # names a user might pick
    "Pinku": "पिंकू", "Dhoni": "धोनी", "Jerry": "जेरी",
}
PRESETS = ["Bucky", "Zoro", "Koko", "Chiku"]
# the three phrases the always-on keyword spotter listens for: <name>, <name> emergency, <name> cancel
PHRASES = {"wake": ("", ""), "emergency": ("emergency", "इमरजेंसी"), "cancel": ("cancel", "कैंसल")}

# everyday sentences without any name. The second group are near misses for the presets:
# बकरी/बक्सा~Bucky, बाकी~Bucky, जोरदार~Zoro, रोको~Koko/Zoro, चीकू/चिकन~Chiku, कोको~Koko, कैंसल/इमरजेंसी alone
NEGATIVES = [
    "आज मौसम बहुत अच्छा है", "मुझे भूख लगी है क्या खाऊँ", "कल सुबह जल्दी उठना है", "मेरा फोन चार्ज नहीं हो रहा",
    "ट्रैफिक बहुत ज़्यादा है आज", "चलो चाय पीते हैं", "क्या तुमने खाना खा लिया", "मम्मी ने बुलाया है घर जाना है",
    "ये गाना बहुत अच्छा है दोबारा चलाओ", "कल क्रिकेट मैच देखने चलेंगे", "मुझे नींद आ रही है", "बारिश होने वाली है छाता ले लो",
    "दुकान से दूध और ब्रेड ले आना", "आज ऑफिस में बहुत काम था", "इस रविवार को कहीं घूमने चलें", "तुम्हारा नया फोन कितने का है",
    "बच्चे स्कूल से आ गए क्या", "सब्ज़ी में नमक ज़्यादा है", "भाई कितने बजे आओगे", "इंटरनेट बहुत स्लो चल रहा है",
    "यार मुझे बहुत हँसी आ रही है", "आज की न्यूज़ सुनी क्या", "आपका ऑर्डर घर पहुँच गया है", "डॉक्टर ने दवाई बताई है",
    "मैं ऑफिस से निकल रहा हूँ", "यह रास्ता बहुत लंबा है", "कोई दरवाज़े पर है", "चलो आज कहीं बाहर खाना खाते हैं",
    "मुझे कल की मीटिंग के नोट्स चाहिए", "बिजली का बिल जमा करना है",
]
NEAR_MISSES = [
    "बाकी सब ठीक है ना", "बकरी को चारा डाल दो", "बक्सा ऊपर रख दो", "जोरदार बारिश हो रही है", "रोको रोको गाड़ी रोको",
    "चीकू का शेक पीना है", "आज खाने में चिकन बना लो", "कोको पाउडर खत्म हो गया है", "टिकट कैंसल करना है", "इमरजेंसी मीटिंग है ऑफिस में",
]

# Help calls that need no name and no speech-to-text: said alone, they should fire the emergency keyword spotter.
# label -> (text the spotter is given, Devanagari that is spoken)
HELP_CALLS = {
    "bachao": ("bachao", "बचाओ"), "bachao_bachao": ("bachao bachao", "बचाओ बचाओ"), "help": ("help", "हेल्प"),
    "help_me": ("help me", "हेल्प मी"), "madad": ("madad", "मदद"),
}
# everyday sentences that sound a bit like the help calls (बचा हुआ~bachao, बच्चों~bachao, हेलो~help, हेल्थ~help, मदद alone is a real call)
HELP_NEAR_MISSES = [
    "बचा हुआ खाना फ्रिज में रख दो", "बच्चों को खाना खिलाओ", "हेलो कैसे हो आप", "हेल्थ चेकअप कराना है", "ये बच्चा बहुत शरारती है",
    "मुझे हेयर कट कराना है", "कल पेपर है पढ़ाई करनी है", "बस स्टॉप कहाँ है",
]
