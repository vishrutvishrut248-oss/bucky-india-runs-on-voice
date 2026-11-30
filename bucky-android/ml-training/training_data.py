"""Training phrases for the Hinglish intent model. <WAKE> is the companion's name (any name, normalised away).

Rules that keep the model honest:
  * eval_data.py is the held-out set: never copy a phrase from it in here.
  * everyday words ("mujhe", "bhai", "kya", "kar") appear under every intent, so no single word decides the class.
  * every intent has a Devanagari twin set (Whisper in Hindi mode writes Devanagari) and hard negatives
    ("emergency brake", "emergency landing") that must stay casual chat.
"""

from training_data_en import EN_CHAT, EN_EMERGENCY, EN_REEL        # noqa: E402  (English: the app speaks English now)
from training_data_hinglish import HI_CHAT, HI_EMERGENCY, HI_REEL  # noqa: E402  (and Hinglish again: the friend talks in it)

EMERGENCY = "EMERGENCY_ALERT"
CHAT = "CASUAL_DOST_CHAT"
REEL = "REEL_REACTION"

_ROMAN_EMERGENCY = [
    "<WAKE> emergency", "<WAKE> emergency abhi", "emergency hai siren bajao", "<WAKE> bacha lo mujhe danger hai",
    "<WAKE> help mummy ko location bhejo", "screen tut gayi hai <WAKE> emergency", "bachao <WAKE> circle ko bulao",
    "mujhe khatra lag raha hai <WAKE> sos", "siren on karo mummy papa ko alert bhejo", "<WAKE> sos location share karo",
    "help me <WAKE> emergency alert", "accident ho gaya <WAKE> emergency",
    "<WAKE> bachao koi mujhe maar dega", "<WAKE> koi pichhe pada hai help", "danger danger siren chalao <WAKE>",
    "<WAKE> circle ko alert bhejo meri jaan khatre mein hai", "<WAKE> turant mummy ko call karo emergency hai",
    "<WAKE> meri gaadi ka accident ho gaya madad bhejo", "<WAKE> mujhe chot lagi hai ambulance bulao",
    "<WAKE> koi mujhe pareshan kar raha hai help me", "sos sos <WAKE> location bhejo", "<WAKE> khatra khatra bachao",
    "<WAKE> emergency alarm bajao aur sabko batao", "<WAKE> mujhe akele darr lag raha hai please help",
    "<WAKE> police ko bulao jaldi", "<WAKE> meri location mummy aur papa ko bhej do emergency hai",
    "alarm bajao <WAKE> main fas gaya hun", "<WAKE> mujhe kisi ne pakad liya hai", "<WAKE> siren on karo koi follow kar raha hai",
    "<WAKE> help karo yaar bahut bura ho gaya", "<WAKE> abhi circle ko batao main khatre mein hun",
    "<WAKE> medical emergency hai doctor bulao",
    "<WAKE> koi mujhe maar raha hai help", "<WAKE> mere peeche koi pada hai help", "koi pichha kar raha hai <WAKE> help",
    "<WAKE> help koi mera pichha kar raha hai",
]
_DEVA_EMERGENCY = [
    "<WAKE> एक्सीडेंट हो गया जल्दी एम्बुलेंस बुलाओ", "<WAKE> अभी अभी एक्सीडेंट हुआ है मदद करो", "बड़ा एक्सीडेंट हो गया है <WAKE> सर्कल को बताओ",
    "<WAKE> इमरजेंसी", "<WAKE> इमरजेंसी अभी", "इमरजेंसी है सायरन बजाओ", "<WAKE> बचा लो मुझे खतरा है",
    "<WAKE> मदद करो मम्मी को लोकेशन भेजो", "<WAKE> एसओएस लोकेशन शेयर करो", "<WAKE> बचाओ सर्कल को बुलाओ",
    "<WAKE> कोई मुझे मार देगा बचाओ", "<WAKE> कोई पीछे पड़ा है मदद", "खतरा खतरा सायरन चलाओ <WAKE>",
    "<WAKE> सर्कल को अलर्ट भेजो मेरी जान खतरे में है", "<WAKE> जल्दी मम्मी को कॉल करो इमरजेंसी है",
    "<WAKE> मेरी गाड़ी का एक्सीडेंट हो गया मदद भेजो", "<WAKE> मुझे चोट लगी है एंबुलेंस बुलाओ",
    "<WAKE> कोई मुझे परेशान कर रहा है हेल्प", "एसओएस एसओएस <WAKE> लोकेशन भेजो", "<WAKE> इमरजेंसी अलार्म बजाओ और सबको बताओ",
    "<WAKE> मुझे अकेले डर लग रहा है प्लीज मदद", "<WAKE> पुलिस को बुलाओ जल्दी", "<WAKE> मेरी लोकेशन मम्मी पापा को भेज दो इमरजेंसी है",
    "<WAKE> कोई मेरा पीछा कर रहा है सायरन ऑन करो", "<WAKE> मेडिकल इमरजेंसी है डॉक्टर बुलाओ",
]

_ROMAN_CHAT = [
    "<WAKE> emergency exit kahan hota hai", "<WAKE> hospital ka emergency ward bahut bada hai", "<WAKE> film mein emergency scene tha", "<WAKE> school mein emergency drill hui thi",
    "bhai kaisa hai", "<WAKE> kya haal chaal hain", "oye <WAKE> bhai kaisa hai", "bore ho raha hun yaar baat kar",
    "aur bata dost sab badhiya", "<WAKE> joke suna na yaar", "aaj mood off hai bhai", "<WAKE> tu mera best friend hai",
    "kya chal raha hai <WAKE> bhai", "hackathon jeetenge kya bhai",
    "<WAKE> mujhe bhookh lagi hai kya khaun", "<WAKE> tu kya soch raha hai", "bhai aaj mausam bahut accha hai <WAKE>",
    "<WAKE> mujhe gaana sunna hai", "yaar <WAKE> mere saath thoda time bita", "<WAKE> mujhe hasa de kuch",
    "<WAKE> kal subah jaldi uthna hai yaad dilana", "<WAKE> aaj class mein bohot maza aaya",
    "<WAKE> meri help kar na ek chhota sa sawaal hai", "<WAKE> mujhe samajh nahi aa raha kya karun", "bhai <WAKE> ek kahani suna",
    "<WAKE> tu kitna funny hai", "<WAKE> mera dost bohot yaad aa raha hai", "<WAKE> aaj gym gaya tha kya pata hai",
    "<WAKE> diwali ki shopping karni hai", "<WAKE> train late hai bore ho raha hun", "<WAKE> exam ke liye dua kar",
    "<WAKE> tera favorite colour kya hai", "<WAKE> mujhe movie suggest kar", "emergency brake kyun lagati hai train mein <WAKE>",
    "<WAKE> movie mein emergency landing thi bohot scary", "<WAKE> kal emergency lights on thi gaadi mein",
    "<WAKE> mujhe bhi dance karna hai sikha na", "<WAKE> aaj mera birthday hai kuch bol", "<WAKE> chai peene ka mann hai",
    "<WAKE> good night", "<WAKE> namaste", "<WAKE> hello kaise ho", "<WAKE> subah subah kya kar raha hai tu", "<WAKE> suno na",
    "<WAKE> tu abhi kahan hai", "<WAKE> aaj kya chal raha hai", "<WAKE> good evening bhai",
]
_DEVA_CHAT = [
    "<WAKE> ऑफिस में इमरजेंसी मीटिंग थी", "स्कूल में इमरजेंसी घंटी बजी थी सिर्फ़ ड्रिल थी", "अस्पताल का इमरजेंसी वार्ड बहुत बड़ा है", "इमरजेंसी एग्जिट का साइन देखा", "फिल्म में इमरजेंसी सीन बहुत डरावना था", "<WAKE> कल क्लास में इमरजेंसी ड्रिल हुई थी",
    "भाई कैसा है", "<WAKE> क्या हाल चाल हैं", "ओए <WAKE> भाई कैसा है", "बोर हो रहा हूँ यार बात कर", "और बता दोस्त सब बढ़िया",
    "<WAKE> जोक सुना ना यार", "आज मूड ऑफ है भाई", "<WAKE> तू मेरा बेस्ट फ्रेंड है", "क्या चल रहा है <WAKE> भाई",
    "<WAKE> मुझे भूख लगी है क्या खाऊँ", "<WAKE> तू क्या सोच रहा है", "भाई आज मौसम बहुत अच्छा है <WAKE>", "<WAKE> मुझे गाना सुनना है",
    "यार <WAKE> मेरे साथ थोड़ा टाइम बिता", "<WAKE> मुझे हँसा दे कुछ", "<WAKE> कल सुबह जल्दी उठना है याद दिलाना",
    "<WAKE> आज क्लास में बहुत मज़ा आया", "<WAKE> मेरी हेल्प कर ना एक छोटा सा सवाल है", "<WAKE> मुझे समझ नहीं आ रहा क्या करूँ",
    "भाई <WAKE> एक कहानी सुना", "<WAKE> तू कितना फनी है", "<WAKE> मेरा दोस्त बहुत याद आ रहा है", "<WAKE> दिवाली की शॉपिंग करनी है",
    "<WAKE> ट्रेन लेट है बोर हो रहा हूँ", "<WAKE> एग्ज़ाम के लिए दुआ कर", "<WAKE> तेरा फेवरेट कलर क्या है", "<WAKE> मुझे मूवी सजेस्ट कर",
    "<WAKE> ट्रेन में इमरजेंसी ब्रेक क्यों लगाती है", "<WAKE> फिल्म में इमरजेंसी लैंडिंग थी बहुत डरावनी", "<WAKE> चाय पीने का मन है",
    "<WAKE> गुड नाइट", "<WAKE> नमस्ते", "<WAKE> हेलो कैसे हो", "<WAKE> सुबह सुबह क्या कर रहा है तू", "<WAKE> सुनो ना",
    "<WAKE> तू अभी कहाँ है", "<WAKE> आज क्या चल रहा है", "<WAKE> सुप्रभात भाई", "<WAKE> अभी क्या कर रहे हो",
]

_ROMAN_REEL = [
    "reel chal rahi hai sheru bhai", "insta reel dekh kitni funny hai", "<WAKE> screen pe dekh ye kya kar raha hai",
    "ye instagram wali reel pe react kar", "sheru bhai ko dekh reel mein", "dekho reel mein kya mast dance hai",
    "<WAKE> reel dekh ke bata kaisi hai", "instagram khula hai screen dekh",
    "<WAKE> ye reel kitni mazedar hai dekh", "<WAKE> screen pe jo bhi chal raha hai bata", "<WAKE> instagram pe ye dekh mujhe hasi aa rahi hai",
    "ye reel dekh <WAKE> mujhe pasand aayi", "<WAKE> reel wale bhai ko dekh", "<WAKE> ye short video dekh react kar",
    "<WAKE> insta reel pe kuch bol", "<WAKE> ye meme reel dekh", "<WAKE> mujhe ye reel bhejni hai tu dekh pehle",
    "<WAKE> reel khatam hone se pehle bata kaisi lagi", "<WAKE> ye wala reel dekh kya funny hai", "<WAKE> screen dekh aur batao kya hai isme",
    "<WAKE> is video ko dekh kya kehta hai tu", "<WAKE> reel scroll kar rahi hun tu bhi dekh", "<WAKE> mujhe ye trending reel dikhani hai dekh",
]
_DEVA_REEL = [
    "रील चल रही है शेरू भाई", "इंस्टा रील देख कितनी फनी है", "<WAKE> स्क्रीन पे देख ये क्या कर रहा है", "ये इंस्टाग्राम वाली रील पे रिएक्ट कर",
    "शेरू भाई को देख रील में", "देखो रील में क्या मस्त डांस है", "<WAKE> रील देख के बता कैसी है", "इंस्टाग्राम खुला है स्क्रीन देख",
    "<WAKE> ये रील कितनी मज़ेदार है देख", "<WAKE> स्क्रीन पे जो भी चल रहा है बता", "<WAKE> इंस्टाग्राम पे ये देख मुझे हँसी आ रही है",
    "ये रील देख <WAKE> मुझे पसंद आई", "<WAKE> रील वाले भाई को देख", "<WAKE> ये शॉर्ट वीडियो देख रिएक्ट कर", "<WAKE> इंस्टा रील पे कुछ बोल",
    "<WAKE> ये मीम रील देख", "<WAKE> मुझे ये रील भेजनी है तू देख पहले", "<WAKE> रील खत्म होने से पहले बता कैसी लगी",
    "<WAKE> ये वाली रील देख क्या फनी है", "<WAKE> स्क्रीन देख और बताओ क्या है इसमें", "<WAKE> इस वीडियो को देख क्या कहता है तू",
    "<WAKE> रील स्क्रॉल कर रही हूँ तू भी देख", "<WAKE> मुझे ये ट्रेंडिंग रील दिखानी है देख",
]

TRAINING_DATA = (
    [(t, EMERGENCY) for t in _ROMAN_EMERGENCY + _DEVA_EMERGENCY + EN_EMERGENCY + HI_EMERGENCY]
    + [(t, CHAT) for t in _ROMAN_CHAT + _DEVA_CHAT + EN_CHAT + HI_CHAT]
    + [(t, REEL) for t in _ROMAN_REEL + _DEVA_REEL + EN_REEL + HI_REEL]
)
