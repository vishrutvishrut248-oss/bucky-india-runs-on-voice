"""Held-out evaluation set for the Hinglish intent model.

None of these phrases (nor their Devanagari twins) is in TRAINING_DATA; keep it that way, otherwise the
accuracy number means nothing. Written by hand, so it measures phrasing the model has not seen, NOT real
speech from real people: collect transcripts from real users before trusting the number.

Labels: EMERGENCY_ALERT, CASUAL_DOST_CHAT, REEL_REACTION.  "tricky" cases mention an emergency word without
being one (a meeting, a film): the cancel window is what protects against those on a phone, but the model
should still get them right when it can.
"""

E, C, R = "EMERGENCY_ALERT", "CASUAL_DOST_CHAT", "REEL_REACTION"

ROMAN = [
    # emergency
    ("bucky mujhe bachao", E), ("bucky please help karo koi mere peeche hai", E), ("emergency emergency bucky", E),
    ("bucky mujhe darr lag raha hai siren chalu karo", E), ("bhai danger mein hun circle ko bata do", E),
    ("bucky sos bhejo mummy ko", E), ("bucky meri location sabko bhej do abhi", E), ("koi mera peecha kar raha hai bucky help", E),
    ("bucky accident ho gaya hai jaldi bulao", E), ("mujhe khatra hai bucky alarm bajao", E), ("bucky bachao bachao", E),
    ("siren bajao bucky mujhe madad chahiye", E), ("bucky emergency situation hai circle alert bhejo", E),
    ("bucky mera phone tut gaya hai emergency", E), ("bucky papa ko bulao jaldi", E), ("help help bucky", E),
    ("bucky ye log mujhe pareshan kar rahe hain madad karo", E), ("bucky sos sos", E),
    ("bucky mera pura circle alert karo location ke saath", E), ("bucky alarm chalu karo koi follow kar raha hai", E),
    ("emergency hai bucky please", E), ("bucky mujhe turant madad chahiye", E), ("bucky bacha lo yaar", E),
    # chat
    ("bucky kya kar raha hai", C), ("oye bucky aaj ka din bohot lamba tha", C), ("bucky ek mast joke suna", C),
    ("bhai tu hai kahan aajkal", C), ("bucky mujhe neend nahi aa rahi", C), ("aaj kya khaya tune", C),
    ("bucky mera mood kharab hai", C), ("yaar bore ho gaya bucky kuch bol", C), ("bucky tujhe kaun sa gana pasand hai", C),
    ("kal exam hai bucky tension ho rahi hai", C), ("bucky good morning", C), ("bhai sun na ek baat bolni thi", C),
    ("bucky tu kaisa hai aaj", C), ("mujhe kuch mast sa bata bucky", C), ("yaar bucky tu best hai", C),
    ("bucky hackathon ke liye best of luck bol", C), ("bucky mujhe motivate kar na", C), ("bucky tu mera dost hai na", C),
    ("bucky kal ka plan kya hai", C), ("chal bucky thodi baat karte hain", C), ("bucky ek shayari suna", C),
    ("bhai mujhe pizza khana hai bucky", C), ("bucky tu thak gaya kya", C), ("bucky aaj office mein bohot kaam tha", C),
    # reel
    ("bucky ye reel dekh", R), ("bucky instagram pe kya chal raha hai dekh", R), ("ye video kitni funny hai bucky screen dekh", R),
    ("bucky reel pe react kar", R), ("dekh dekh ye kya hai reel mein", R), ("bucky insta khola hai dekh ke bata", R),
    ("bucky ye wala reel dekh kitna mast hai", R), ("screen pe dekh bucky ye kya chal raha hai", R),
    ("bucky is reel ko dekh ke batao kaisa hai", R), ("ye reel dekh ke hasi aa gayi bucky tu bhi dekh", R),
    ("bucky instagram reel pe comment bol", R), ("bucky ye dance dekh reel mein", R), ("reel mein ye banda kya kar raha hai bucky", R),
    ("bucky meri screen dekh", R), ("dekh bucky ye reel viral hai", R), ("bucky ye video dekh aur react kar", R),
    ("instagram khol ke dekh bucky", R), ("bucky is reel ka kya scene hai", R), ("bucky ye food reel dekh bhookh lag gayi", R),
    ("bucky gym wali reel dekh", R), ("bucky is reel pe tera kya khayal hai", R), ("ye insta reel dekh bucky mast hai", R),
    ("bucky screen pe jo chal raha hai uspe bol", R), ("reel dekh ke batao bucky", R), ("bucky ye clip dekh kitni zabardast hai", R),
]

DEVANAGARI = [
    ("बकी मुझे बचाओ", E), ("इमरजेंसी इमरजेंसी बकी", E), ("बकी मुझे खतरा है सायरन बजाओ", E), ("बकी मम्मी को लोकेशन भेजो मदद चाहिए", E),
    ("बकी कोई मेरा पीछा कर रहा है", E), ("इमरजेंसी है जल्दी सर्कल को बताओ", E), ("बकी एसओएस भेजो", E),
    ("बकी मुझे डर लग रहा है मदद करो", E), ("बकी एक्सीडेंट हो गया है", E), ("बकी बचा लो यार", E), ("बकी अलार्म बजाओ खतरा है", E),
    ("बकी पापा को बुलाओ जल्दी", E), ("मेरा फोन टूट गया है बकी इमरजेंसी", E), ("बकी सबको मेरी लोकेशन भेज दो", E),
    ("बकी मुझे तुरंत मदद चाहिए", E),
    ("बकी क्या कर रहा है", C), ("ओए बकी आज का दिन बहुत लंबा था", C), ("बकी एक जोक सुना", C), ("भाई तू कैसा है", C),
    ("बकी मुझे नींद नहीं आ रही", C), ("यार बोर हो गया कुछ बोल", C), ("बकी मेरा मूड खराब है", C), ("बकी तू मेरा दोस्त है ना", C),
    ("बकी गुड मॉर्निंग", C), ("चल बकी थोड़ी बात करते हैं", C), ("बकी एक शायरी सुना", C), ("बकी कल का प्लान क्या है", C),
    ("भाई मुझे पिज़्ज़ा खाना है", C), ("बकी हैकथॉन के लिए बेस्ट ऑफ लक बोल", C), ("बकी तू थक गया क्या", C),
    ("बकी ये रील देख", R), ("बकी इंस्टाग्राम पर क्या चल रहा है देख", R), ("ये वीडियो कितना फनी है बकी स्क्रीन देख", R),
    ("बकी रील पर रिएक्ट कर", R), ("देख देख ये रील में क्या है", R), ("बकी इंस्टा खोला है देख के बता", R),
    ("बकी स्क्रीन पर देख ये क्या चल रहा है", R), ("बकी इस रील को देख के बताओ कैसी है", R), ("बकी ये डांस देख रील में", R),
    ("बकी मेरी स्क्रीन देख", R), ("देख बकी ये रील वायरल है", R), ("बकी ये वीडियो देख और रिएक्ट कर", R),
    ("इंस्टाग्राम खोल के देख बकी", R), ("बकी ये फूड रील देख भूख लग गई", R), ("रील देख के बताओ बकी", R),
]

TRICKY = [
    ("bucky kal office mein emergency meeting thi", C), ("bucky emergency exit kahan hota hai movie mein", C),
    ("bucky aaj hospital ka emergency ward dekha", C), ("bhai emergency fund kitna rakhna chahiye", C),
    ("bucky tu meri help kar sakta hai assignment mein", C), ("bucky is movie mein danger scene bohot mast tha", C),
    ("बकी कल ऑफिस में इमरजेंसी मीटिंग थी", C), ("बकी फिल्म में खतरा वाला सीन बहुत मस्त था", C),
]

SETS = {"roman": ROMAN, "devanagari": DEVANAGARI, "tricky": TRICKY}
