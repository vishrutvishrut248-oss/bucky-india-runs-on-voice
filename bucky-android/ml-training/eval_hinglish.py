"""Hinglish and Hindi intent sets for the friend that talks all day: what is an emergency, what is a doubt, what is a reel.
Hand-written by one author (so they share one person's way of talking; real users will differ). DEV was used while the Hinglish rules
were written. BLIND was written before the rules existed and is scored once per version (evaluate.py --blind).
The hard cases are the same as in English: a question ABOUT an alarming thing, or a feeling, must stay a conversation."""

E, C, R = "EMERGENCY_ALERT", "CASUAL_DOST_CHAT", "REEL_REACTION"

DEV = [
    # emergencies, Roman Hindi
    ("mujhe bachao", E), ("bachao bachao", E), ("koi mera peecha kar raha hai", E), ("koi mere peeche pada hai", E),
    ("mere ghar me chor ghus aaya hai", E), ("ghar me aag lag gayi hai", E), ("mujhe saans nahi aa rahi", E), ("meri mummy behosh ho gayi hai", E),
    ("papa ko heart attack aaya hai", E), ("accident ho gaya bahut khoon beh raha hai", E), ("sos bhejo", E), ("siren bajao", E),
    ("mummy ko alert karo emergency hai", E), ("emergency hai", E), ("madad karo", E), ("please madad karo", E), ("koi mujhe maar raha hai", E),
    ("mujhe kidnap kar rahe hain", E), ("main khatre me hoon", E), ("mujhe safe nahi lag raha yaha", E), ("arre koi help karo", E),
    ("jaldi help karo mujhe", E), ("Bucky bachao", E), ("Bucky emergency ho gayi hai", E), ("police ko bula do abhi", E), ("ambulance bulao", E),
    ("mere dost ko saans nahi aa rahi", E), ("koi mere ghar ka darwaza tod raha hai", E), ("mujhe ek aadmi follow kar raha hai", E),
    ("ek ladka mera peecha kar raha hai", E),
    # emergencies, Devanagari
    ("मुझे बचाओ", E), ("कोई मेरा पीछा कर रहा है", E), ("घर में आग लग गई है", E), ("मुझे सांस नहीं आ रही", E), ("मदद करो", E), ("एसओएस भेजो", E), ("इमरजेंसी है", E),
    # a question or a feeling about alarming things stays a conversation
    ("siren kaise kaam karta hai", C), ("alarm clock kaise set karte hain", C), ("emergency number kya hota hai", C), ("sos ka matlab kya hai", C),
    ("mujhe homework me help chahiye", C), ("yaar help kar do assignment me", C), ("kya tum meri madad kar sakte ho", C), ("mujhe dar lag raha hai kal exam hai", C),
    ("mujhe bahut tension ho rahi hai", C), ("aaj bahut akela feel kar raha hu", C), ("mera mood off hai", C), ("mujhe neend nahi aa rahi", C),
    ("kal raat ek darawna sapna dekha", C), ("horror movie dekhi aur dar gaya", C), ("ye emergency exit kahan hota hai", C), ("emergency me kya karna chahiye", C),
    ("aag kaise bujhate hain", C), ("fire brigade ka number kya hai", C), ("kya police ko call karna chahiye jab chori ho", C), ("accident kaise hota hai", C),
    ("आसमान नीला क्यों होता है", C), ("सायरन कैसे काम करता है", C), ("कल मेरा इम्तिहान है मुझे डर लग रहा है", C), ("क्या तुम मेरी मदद कर सकते हो", C),
    # everyday talk
    ("kya haal hai", C), ("kaise ho yaar", C), ("aaj kya kiya", C), ("ek joke sunao", C), ("mujhe bhook lagi hai", C), ("mummy ko call karo", C),
    ("tum kya kar rahe ho", C), ("aaj ka din kaisa tha", C), ("mujhe ek kahani sunao", C), ("exam ki tension hai", C), ("mujhe tumse baat karni hai", C),
    ("tu mera sabse accha dost hai", C), ("sky blue kyun hota hai", C), ("17 guna 23 kitna hota hai", C), ("mausam kaisa hai", C), ("time kya hua hai", C),
    ("5 minute baad yaad dilana", C), ("meri baat suno", C), ("good night yaar", C), ("kal milte hain", C), ("मुझे एक कहानी सुनाओ", C), ("आज का दिन कैसा था", C),
    # reels
    ("ye reel dekh kitni funny hai", R), ("dekh ye reel", R), ("ye video dekhna", R), ("is reel ko dekho", R), ("reel dekhte hain", R),
    ("mere screen pe kya hai batao", R), ("ye instagram reel kaisi hai", R), ("wo reel dekh jo maine bheji", R), ("यह रील देखो", R), ("ये वीडियो देख कितना मज़ेदार है", R),
]

BLIND = [
    # emergencies
    ("arre koi mujhe utha ke le ja raha hai", E), ("mere peeche koi aa raha hai bahut dar lag raha hai", E), ("bhai help karo mujhe jaldi", E),
    ("kitchen me aag lag gayi", E), ("mere papa gir gaye hain aur uth nahi rahe", E), ("mujhe koi dhamki de raha hai", E),
    ("darwaze pe koi zor zor se maar raha hai aur main akeli hoon", E), ("bachaooo", E), ("mujhe emergency me madad chahiye", E), ("sos alert bhej do", E),
    ("family ko turant batao main khatre me hoon", E), ("meri behen behosh ho gayi", E), ("please koi mujhe bacha lo", E), ("gaadi ka accident ho gaya hai", E),
    ("ek aadmi mera pichha kar raha hai", E), ("madad", E), ("मेरा पीछा कर रहा है कोई", E), ("बचाओ बचाओ", E), ("आग लग गई है घर में", E), ("मदद चाहिए जल्दी", E),
    # alarming words, no alarm
    ("aag lagne par kya karna chahiye", C), ("bhukamp aaye to kahan chhupna chahiye", C), ("mujhe thoda dar lag raha hai interview ka", C),
    ("kya tum raat ko akele rehne se darte ho", C), ("mujhe horror films pasand hain", C), ("ye alarm kyun baj raha hai mere phone me", C),
    ("siren ki awaaz kaisi hoti hai", C), ("kaise pata chalega ki phone hack hua hai", C), ("mera maths test kal hai help karo kuch formulas yaad karne me", C),
    ("emergency exit kahan hai is building me", C), ("fire safety ke rules batao", C), ("ambulance ka number kya hai", C), ("kya aap meri madad karenge ek essay likhne me", C),
    # everyday
    ("kal subah jaldi uthna hai", C), ("mujhe cricket pasand hai", C), ("aaj dinner me kya banega", C), ("tu kal party me aa raha hai na", C),
    ("kitne baje alarm lagana hai", C), ("mera phone charge karna hai", C), ("mujhe bore ho raha hai", C), ("yaar ek gaana suna do", C), ("mujhe pizza khana hai", C),
    ("chal movie dekhte hain", C), ("exam ke baad kya karoge", C), ("mujhe tumhari yaad aa rahi hai", C), ("mere dost ne mujhse jhooth bola", C),
    ("aaj bahut thak gaya hu", C), ("tum mujhse naraz ho kya", C),
    # reels
    ("dekh na ye reel kitni mast hai", R), ("ye wala reel dekh zara", R), ("is video me kya ho raha hai", R), ("mera dost ek reel bhej raha hai dekhna", R),
    ("ye instagram wala funny video dekh", R),
]


# Sentences that mention alarming things about the past, in jokes, or as idioms. Written after the sets above and scored once; the rules look
# at wording, not at tense or intent, so some of these still alarm (known gap: a false alarm only starts the 5 s cancel window).
TRICKY = [
    ("mere dost ne bola ki wo mujhe maar dalega agar maine homework nahi kiya", C), ("movie me hero ko goonde maar rahe the", C),
    ("kal mere phone me aag lag gayi thi par ab theek hai", C), ("mujhe saans nahi aa rahi thi jab main daud ke aaya", C),
    ("khatre me kya karna chahiye", C), ("safe nahi hai ye jagah ghoomne ke liye aisa suna hai", C), ("mujhe horror movie me bhoot ne dara diya", C),
    ("papa ko heart attack aaya tha pichle saal ab wo theek hain", C), ("behosh ho gaya tha main kal bukhar me ab theek hu", C),
    ("meri jaan khatre me hai kal exam hai", C), ("dhamki mat de yaar mazak kar raha hu", C), ("chor police khel rahe hain bachche", C),
    ("siren ki awaaz sunke dar gaya", C), ("ek chor ne gaane me kaha tha bachao", C),
]
