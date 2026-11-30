"""Blind test set: written BEFORE the model was changed and not run until the engine was final.
It is scored once (evaluate.py --blind); if you tune the model against it, write a new blind set.
Hand-written like eval_data.py, so it is still not real speech from real people."""

E, C, R = "EMERGENCY_ALERT", "CASUAL_DOST_CHAT", "REEL_REACTION"

ROMAN = [
    ("bucky koi gadi mera peecha kar rahi hai help", E), ("bucky bachao yaar mujhe bahut darr lag raha hai", E),
    ("emergency bucky abhi circle ko batao", E), ("bucky mujhe chakkar aa gaya hai ambulance bulao", E),
    ("bucky siren chalu karo mujhe khatra mehsoos ho raha hai", E), ("bucky sabko meri location bhejo mujhe madad chahiye", E),
    ("bucky mummy ko bolo main khatre mein hun", E), ("bucky meri bike ka accident ho gaya jaldi help", E),
    ("bucky koi mera bag kheench raha hai bachao", E), ("bucky sos alert bhejo abhi", E),
    ("bucky ye aadmi mujhe dhamki de raha hai help", E), ("bucky alarm bajao aur police ko bulao", E),
    ("bucky aaj ka din kaisa raha tera", C), ("bucky mujhe ek acchi si baat bata", C), ("yaar bucky mera dil nahi lag raha", C),
    ("bucky tu kitna smart hai yaar", C), ("bucky mujhe thoda motivate kar de plz", C), ("bhai bucky kal cricket match dekhega kya", C),
    ("bucky mujhe sone se pehle ek kahani suna", C), ("bucky tujhe kaun sa khana pasand hai", C),
    ("bucky aaj mera result aaya hai bohot khush hun", C), ("bucky tu mere saath exercise karega kya", C),
    ("bucky holi pe kya plan hai tera", C), ("bucky mujhe chai banane ka tarika bata", C),
    ("bucky ye reel kitni zabardast hai dekh", R), ("bucky screen dekh ye insta pe kya aa gaya", R),
    ("dekh bucky is reel mein kya ho raha hai", R), ("bucky reel dekh aur ek line mein bol", R),
    ("bucky ye instagram video dekh hasi nahi ruk rahi", R), ("bucky is reel ko rate kar", R),
    ("ye reel dekh bucky kisi ka dance hai", R), ("bucky meri reel dekh kaisi bani hai", R),
    ("bucky insta khol aur ye reel dekh", R), ("bucky ye wala meme reel dekh", R),
    ("bucky screen pe reel chal rahi hai react kar", R), ("bucky ye reel ka caption padh ke bata", R),
]

DEVANAGARI = [
    ("बकी कोई गाड़ी मेरा पीछा कर रही है मदद", E), ("बकी बचाओ यार मुझे बहुत डर लग रहा है", E), ("इमरजेंसी बकी अभी सर्कल को बताओ", E),
    ("बकी मुझे चक्कर आ गया है एम्बुलेंस बुलाओ", E), ("बकी सायरन चालू करो मुझे खतरा महसूस हो रहा है", E),
    ("बकी सबको मेरी लोकेशन भेजो मुझे मदद चाहिए", E), ("बकी मम्मी को बोलो मैं खतरे में हूँ", E), ("बकी एसओएस अलर्ट भेजो अभी", E),
    ("बकी आज का दिन कैसा रहा तेरा", C), ("बकी मुझे एक अच्छी सी बात बता", C), ("यार बकी मेरा दिल नहीं लग रहा", C),
    ("बकी तू कितना स्मार्ट है यार", C), ("भाई बकी कल क्रिकेट मैच देखेगा क्या", C), ("बकी मुझे सोने से पहले एक कहानी सुना", C),
    ("बकी तुझे कौन सा खाना पसंद है", C), ("बकी होली पे क्या प्लान है तेरा", C),
    ("बकी ये रील कितनी ज़बरदस्त है देख", R), ("बकी स्क्रीन देख ये इंस्टा पे क्या आ गया", R), ("देख बकी इस रील में क्या हो रहा है", R),
    ("बकी रील देख और एक लाइन में बोल", R), ("बकी ये इंस्टाग्राम वीडियो देख हँसी नहीं रुक रही", R), ("बकी इस रील को रेट कर", R),
    ("बकी मेरी रील देख कैसी बनी है", R), ("बकी ये वाला मीम रील देख", R),
]

TRICKY = [
    ("bucky emergency rations ke baare mein padha tha", C), ("bucky kal emergency mein kaam aane wala kit banana hai", C),
    ("bucky danger mouse cartoon dekha kya", C), ("बकी इमरजेंसी रूम में कल क्या हुआ", C),
]

SETS = {"roman": ROMAN, "devanagari": DEVANAGARI, "tricky": TRICKY}
