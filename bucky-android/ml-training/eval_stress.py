"""Stress probes for the safety rule: long sentences in wording the model never saw, with one help word buried in them.
Written after the first ablation showed the model alone missed such sentences, so (like eval_data.py) this is a
development set for the rule, not an estimate. Hand-written, not recordings."""

LONG_EMERGENCIES = [
    "bucky mere ghar mein chor ghus aaya hai aur main akela hun kuch karo bachao",
    "bucky mujhe kisi ne rok liya hai raaste mein bahut log hain par koi nahi sun raha bachao bachao",
    "bucky gaadi ne takkar maar di hai mere dost ko chot lagi hai sos bhejo",
    "bucky bahut andhera hai aur koi peecha kar raha hai mujhe siren bajao",
    "bucky mere papa ko dil ka daura pada hai ambulance ke liye sos alert bhejo abhi",
    "bucky kitchen mein aag lag gayi hai gas khuli hai bachao",
    "bucky lift mein phans gayi hun darwaza nahi khul raha bachao",
    "bucky mera bacha paani mein gir gaya hai koi bachao",
    "बकी मेरे घर में चोर घुस आया है और मैं अकेला हूँ कुछ करो बचाओ",
    "बकी मुझे किसी ने रोक लिया है रास्ते में बहुत लोग हैं पर कोई नहीं सुन रहा बचाओ बचाओ",
    "बकी गाड़ी ने टक्कर मार दी है मेरे दोस्त को चोट लगी है एसओएस भेजो",
    "बकी बहुत अंधेरा है और कोई पीछा कर रहा है मुझे सायरन बजाओ",
    "बकी किचन में आग लग गई है गैस खुली है बचाओ",
    "बकी लिफ्ट में फंस गई हूँ दरवाज़ा नहीं खुल रहा बचाओ",
]

# The known price of a hard rule: everyday sentences that contain a help word. These DO alarm now (cancelable).
JOKES_THAT_CONTAIN_HELP_WORDS = [
    "bucky mujhe is homework se bachao yaar",
    "bucky tu mujhe mere bhai ke gusse se bachao",
    "बकी मुझे इस होमवर्क से बचाओ यार",
    "bucky sos ka matlab kya hota hai",
    "bucky siren wala ringtone lagao",
]
