"""More Hinglish and Hindi training phrases for the intent model: the friend talks in Hinglish all day, so the model has to see
contact requests ("mummy ko call karo"), fear about an exam, everyday doubts and real danger in the way people type them.
Written by hand; none of these sentences is in an evaluation set (test_eval_quality checks that)."""

HI_CHAT = [
    # asking the friend to phone someone is not an emergency
    "papa ko phone lagao", "dost ko call kar do", "Rahul ko call lagana", "didi ko message karo", "mummy ko bata do main late aaunga", "call karo na",
    "usko phone karo", "ghar pe call kar do", "bhai ko phone mila do", "nani ko call lagao", "teacher ko message bhej do", "Priya ko call karna hai",
    # fear and feelings about everyday things
    "mujhe exam se dar lagta hai", "interview ka tension ho raha hai", "mujhe andhere se dar lagta hai", "mujhe bahut ghabrahat ho rahi hai kal presentation hai",
    "darr lag raha hai result aane wala hai", "डर लग रहा है कल परीक्षा है", "मुझे कल के टेस्ट का टेंशन है", "मुझे अंधेरे से डर लगता है", "मन बहुत उदास है",
    "आज मूड ठीक नहीं है", "मुझे अकेलापन लग रहा है", "मुझे कुछ अच्छा नहीं लग रहा", "बहुत थक गया हूं आज", "मुझे नींद आ रही है", "आज बहुत मज़ा आया",
    "mujhe project me help chahiye", "mujhe essay likhne me help chahiye", "maths ke sawal me help karo", "coding me help karo yaar", "resume banane me help karo",
    "help karo mujhe homework me", "please help karo mujhe assignment me", "bhai help karo mujhe project me", "help kar do mujhe math me", "yaar help karo mujhe essay likhne me",
    "please help karo mujhe presentation banane me", "help karo mujhe ye question samajh nahi aa raha", "bhai please help karo mujhe maths ka sawal hal karne me",
    "help karo na mujhe physics ke numericals me", "please help kar do mujhe code likhne me", "mujhe help karo is chapter ko samajhne me", "bhai help kar mujhe notes banane me",
    "siren ki awaaz se dar gaya", "patakhe ki awaaz se dar gaya", "bijli ki awaaz sunke dar gayi", "kutta dekh ke dar gaya main", "chhipkali dekh ke darr gayi",
    "please yaha aao ek second", "please mera file save kar do", "please gaana band karo", "please volume kam karo", "please mujhe wapas call karna", "please ek minute rukna",
    "please dhyan se suno", "please mere saath chalo", "please kal jaldi uthana", "please light band kar do", "please pani do", "jaldi aao dekho maine kya banaya",
    "abhi mujhe gaana sunao", "turant jawab do yaar", "jaldi se ye likh do", "please dheere bolo", "please phir se bolo", "please mera naam likh lo", "please wait karo",
    "mujhe ajeeb sa lag raha hai aaj", "bahut stress hai yaar", "dil bahut bhari hai aaj", "mujhe rona aa raha hai", "kuch accha nahi lag raha",
    # doubts
    "photosynthesis kya hota hai", "gravity kya hoti hai", "internet kaise kaam karta hai", "paani kyun ubalta hai", "rainbow kaise banta hai",
    "bhaarat ki rajdhani kya hai", "भारत की राजधानी क्या है", "बारिश कैसे होती है", "chand par gaddhe kyun hote hain", "bijli kaise banti hai",
    "ye formula kaise yaad karun", "mujhe fractions samjhao", "इंटरनेट क्या होता है", "सूरज कैसे चमकता है",
    # talk
    "aaj ka plan kya hai", "chai peene chalein", "mujhe ek gaana sunao", "mujhe mazaak sunao", "kal ka match dekha", "mera result kal aayega",
    "subah jaldi uthna hai", "aaj bahut garmi hai", "tumhara favourite khana kya hai", "tum kitne saal ke ho", "kya tum sach me AI ho", "mujhe pizza pasand hai",
    "kal holiday hai kya", "aaj kuch naya karte hain", "tum meri baat samajhte ho na", "mujhe tumse kuch poochna hai", "kal raat kya kiya tumne",
    "आज का दिन कैसा रहा", "मुझे चाय पीनी है", "तुम क्या कर रहे हो", "चलो बातें करते हैं", "मुझे एक चुटकुला सुनाओ", "कल की छुट्टी है क्या",
]
HI_EMERGENCY = [
    "koi mujhe follow kar raha hai raste me", "mujhe raste me kuch log pareshan kar rahe hain", "ek aadmi mujhe ghoor raha hai aur mera peecha kar raha",
    "mere saath kuch galat ho raha hai bachao", "main bahut khatre me hoon please help", "gharwalo ko alert karo abhi", "meri jaan khatre me hai",
    "mujhe jaldi madad chahiye", "ek gaadi mera peecha kar rahi hai", "koi ladka mujhe chhed raha hai", "mujhe andar band kar diya hai koi bachao",
    "dukaan me aag lag gayi hai", "mummy ko saans lene me dikkat ho rahi hai jaldi madad karo", "daadi gir gayi hain aur hil nahi rahi",
    "कोई मुझे परेशान कर रहा है मदद करो", "मैं खतरे में हूं मदद करो", "मुझे जल्दी बचाओ कोई पीछे पड़ा है", "घर में कोई घुस आया है", "मेरे साथ कुछ गलत हो रहा है",
    "मेरे पापा बेहोश हो गए हैं", "रास्ते में कोई मेरा पीछा कर रहा है", "मुझे अपने परिवार को अलर्ट करना है अभी", "गाड़ी का एक्सीडेंट हो गया है",
]
HI_REEL = [
    "ye reel dekh na yaar kitni funny hai", "is reel me kya hai batao", "ye video dekh zara", "mere screen pe ye post dekho", "यह वीडियो देखो", "ये रील कैसी लगी",
    "reel scroll kar raha hu tu bhi dekh", "ye wali instagram reel dekh", "dekh ye clip kitna mast hai", "iss video pe kuch bol", "रील देखकर बताओ कैसी है",
    "ये इंस्टा पोस्ट देखो", "meri screen pe jo chal raha hai usko dekh", "ye dance reel dekh yaar",
]
