package tn.health.orch.assistant;

import java.util.List;

/**
 * Petite base de connaissances médicales (maladies et médicaments courants), en 3 langues.
 * Informations GÉNÉRALES uniquement : jamais de diagnostic ni de dose personnalisée.
 * Avec un vrai LLM (ANTHROPIC_API_KEY), l'assistant répond à des questions beaucoup plus larges.
 */
final class Connaissances {
    private Connaissances() {}

    record Entree(List<String> cles, String fr, String en, String ar) {}

    static final List<Entree> ENTREES = List.of(
        // ---------------- Maladies ----------------
        new Entree(List.of("hypertension", "tension arterielle", "hta", "high blood pressure", "ضغط الدم"),
            "L'hypertension artérielle est une pression du sang trop élevée dans les artères (en général à partir de 140/90 mmHg mesurés au cabinet). Elle est souvent sans symptôme mais augmente le risque d'infarctus, d'AVC et d'atteinte des reins ; elle se contrôle par moins de sel, de l'activité physique, l'arrêt du tabac et le traitement prescrit, à ne jamais arrêter seul.",
            "High blood pressure (hypertension) means the pressure in your arteries is too high (usually from 140/90 mmHg measured at the clinic). It often has no symptoms but raises the risk of heart attack, stroke and kidney damage; it is controlled with less salt, exercise, quitting smoking and the prescribed treatment, which should never be stopped alone.",
            "ارتفاع ضغط الدم هو ارتفاع ضغط الدم في الشرايين (عادة من 140/90 ملم زئبق). غالبًا بلا أعراض لكنه يزيد خطر الجلطة القلبية والسكتة الدماغية وتلف الكلى؛ يُضبط بتقليل الملح والرياضة والإقلاع عن التدخين والعلاج الموصوف دون إيقافه بمفردك."),
        new Entree(List.of("diabete", "diabetique", "glycemie", "diabetes", "السكري", "سكري"),
            "Le diabète est une maladie où le sucre (glucose) reste trop élevé dans le sang, car l'insuline manque ou agit mal. Signes possibles : grande soif, urines abondantes, fatigue, amaigrissement ; le suivi associe alimentation équilibrée, activité physique, traitement prescrit et contrôle régulier de la glycémie.",
            "Diabetes is a disease in which blood sugar (glucose) stays too high because insulin is missing or works poorly. Possible signs: great thirst, frequent urination, tiredness, weight loss; management combines a balanced diet, exercise, the prescribed treatment and regular blood sugar checks.",
            "السكري مرض يبقى فيه سكر الدم مرتفعًا لأن الأنسولين ناقص أو لا يعمل جيدًا. من أعراضه العطش الشديد وكثرة التبول والتعب ونقص الوزن؛ تتم المتابعة بنظام غذائي متوازن ونشاط بدني والعلاج الموصوف وقياس السكر بانتظام."),
        new Entree(List.of("asthme", "asthma", "الربو", "ربو"),
            "L'asthme est une maladie chronique des bronches : elles se resserrent et provoquent essoufflement, sifflements et toux, surtout la nuit ou à l'effort. Le traitement associe un traitement de fond et un bronchodilatateur de secours ; évitez les déclencheurs (fumée, allergènes) et consultez en urgence si l'essoufflement ne cède pas avec le médicament de secours.",
            "Asthma is a chronic disease of the airways: they tighten and cause breathlessness, wheezing and cough, especially at night or during effort. Treatment combines a daily controller and a rescue bronchodilator; avoid triggers (smoke, allergens) and seek urgent care if breathlessness does not ease with the rescue inhaler.",
            "الربو مرض مزمن في الشعب الهوائية تضيق فتسبب ضيق التنفس والأزيز والسعال خاصة ليلًا أو عند الجهد. يجمع العلاج بين دواء أساسي ودواء موسّع للشعب للطوارئ؛ تجنب المحفزات (الدخان، مسببات الحساسية) واطلب الإسعاف إن لم يخف الضيق بعد دواء الطوارئ."),
        new Entree(List.of("migraine", "صداع نصفي"),
            "La migraine est un mal de tête souvent pulsatile, d'un seul côté, avec nausées et gêne à la lumière ou au bruit, durant de quelques heures à 3 jours. Le repos au calme, l'hydratation et le traitement prescrit aident ; consultez rapidement si le mal de tête est brutal et violent ou s'accompagne de fièvre, de raideur de la nuque, de faiblesse ou de trouble de la parole.",
            "Migraine is a headache, often throbbing and on one side, with nausea and sensitivity to light or noise, lasting a few hours to 3 days. Rest in a quiet place, hydration and the prescribed treatment help; seek care quickly if the headache is sudden and severe or comes with fever, stiff neck, weakness or speech problems.",
            "الصداع النصفي ألم رأس نابض غالبًا في جانب واحد مع غثيان وحساسية للضوء أو الضجيج ويدوم من ساعات إلى 3 أيام. الراحة في مكان هادئ وشرب الماء والعلاج الموصوف تفيد؛ استشر بسرعة إذا كان الصداع مفاجئًا وشديدًا أو مصحوبًا بحمى أو تيبس العنق أو ضعف أو اضطراب في الكلام."),
        new Entree(List.of("grippe", "influenza", "flu", "انفلونزا", "الانفلونزا"),
            "La grippe est une infection virale avec fièvre brutale, courbatures, fatigue, toux et mal de gorge. Repos, hydratation et paracétamol pour la fièvre (en respectant la dose indiquée) ; les antibiotiques sont inutiles car c'est un virus. Consultez en cas de difficulté à respirer, de fièvre persistante plus de 3 jours ou si vous êtes fragile (âge avancé, grossesse, maladie chronique).",
            "Influenza (flu) is a viral infection with sudden fever, body aches, tiredness, cough and sore throat. Rest, fluids and paracetamol for fever (following the stated dose); antibiotics do not help because it is a virus. Seek care if breathing is difficult, fever lasts more than 3 days, or if you are fragile (older age, pregnancy, chronic disease).",
            "الأنفلونزا عدوى فيروسية مع حمى مفاجئة وآلام في الجسم وتعب وسعال والتهاب حلق. الراحة والسوائل والباراسيتامول للحمى (حسب الجرعة المحددة)؛ المضادات الحيوية لا تنفع لأنه فيروس. استشر عند صعوبة التنفس أو حمى تدوم أكثر من 3 أيام أو إذا كنت هشًّا (سن متقدمة، حمل، مرض مزمن)."),
        new Entree(List.of("gastro", "diarrhee", "gastroenterite", "vomissement", "gastroenteritis", "اسهال"),
            "La gastro-entérite est une infection de l'intestin (souvent virale) avec diarrhée, vomissements et parfois fièvre. L'essentiel est de boire souvent par petites quantités (solutés de réhydratation) et de se reposer ; consultez en cas de déshydratation, de sang dans les selles, de fièvre élevée, ou chez un nourrisson ou une personne âgée.",
            "Gastroenteritis is an intestinal infection (often viral) with diarrhea, vomiting and sometimes fever. The key is to drink often in small amounts (oral rehydration solutions) and rest; seek care for dehydration, blood in the stool, high fever, or in an infant or an older person.",
            "التهاب المعدة والأمعاء عدوى معوية (غالبًا فيروسية) مع إسهال وقيء وأحيانًا حمى. الأساس شرب كميات صغيرة بشكل متكرر (محاليل الإماهة) والراحة؛ استشر عند الجفاف أو وجود دم في البراز أو حمى مرتفعة أو لدى الرضيع وكبير السن."),
        new Entree(List.of("allergie", "allergique", "allergy", "حساسية"),
            "Une allergie est une réaction excessive du corps à une substance inoffensive (pollen, acariens, aliments, médicaments) : éternuements, démangeaisons, rougeurs, larmoiement. On évite l'allergène et on utilise l'antihistaminique conseillé par un médecin ou un pharmacien ; appelez le 190 (SAMU) en cas de gonflement du visage ou de la gorge, de difficulté à respirer ou de malaise.",
            "An allergy is an excessive reaction of the body to a harmless substance (pollen, dust mites, food, drugs): sneezing, itching, redness, watery eyes. Avoid the allergen and use the antihistamine advised by a doctor or pharmacist; call 190 (SAMU) for swelling of the face or throat, difficulty breathing or faintness.",
            "الحساسية رد فعل مفرط للجسم تجاه مادة غير ضارة (غبار الطلع، العث، أغذية، أدوية): عطس وحكة واحمرار ودمع. تجنب المادة المسببة واستعمل مضاد الهيستامين الذي ينصح به الطبيب أو الصيدلي؛ اتصل بالرقم 190 (SAMU) عند تورم الوجه أو الحلق أو صعوبة التنفس أو الإغماء."),
        new Entree(List.of("anemie", "anemia", "فقر الدم"),
            "L'anémie est un manque de globules rouges ou d'hémoglobine : fatigue, pâleur, essoufflement, vertiges. Ses causes sont variées (carence en fer, saignements, maladies chroniques), donc une prise de sang est nécessaire avant tout traitement ; ne prenez pas de fer sans avis médical.",
            "Anemia is a shortage of red blood cells or hemoglobin: tiredness, paleness, breathlessness, dizziness. Causes vary (iron deficiency, bleeding, chronic disease), so a blood test is needed before any treatment; do not take iron without medical advice.",
            "فقر الدم نقص في كريات الدم الحمراء أو الهيموغلوبين: تعب وشحوب وضيق تنفس ودوار. أسبابه متعددة (نقص الحديد، نزيف، أمراض مزمنة) لذلك يلزم تحليل دم قبل أي علاج؛ لا تتناول الحديد دون استشارة طبية."),
        new Entree(List.of("infarctus", "crise cardiaque", "heart attack", "جلطة القلب", "نوبة قلبية"),
            "L'infarctus est l'obstruction d'une artère du coeur. Signes : douleur ou serrement dans la poitrine pouvant irradier vers le bras, la mâchoire ou le dos, essoufflement, sueurs, nausées. C'est une urgence vitale : appelez immédiatement le 190 (SAMU), ne conduisez pas vous-même et restez au repos en attendant les secours.",
            "A heart attack is the blockage of a heart artery. Signs: chest pain or tightness that may spread to the arm, jaw or back, breathlessness, sweating, nausea. It is a life-threatening emergency: call 190 (SAMU) immediately, do not drive yourself and rest while waiting for help.",
            "الجلطة القلبية انسداد في شريان القلب. العلامات: ألم أو ضغط في الصدر قد ينتشر إلى الذراع أو الفك أو الظهر، ضيق تنفس، تعرق، غثيان. حالة طارئة تهدد الحياة: اتصل فورًا بالرقم 190 (SAMU)، لا تقد السيارة بنفسك وابق مرتاحًا بانتظار الإسعاف."),
        new Entree(List.of("avc", "accident vasculaire", "stroke", "سكتة دماغية"),
            "L'AVC est l'arrêt de la circulation du sang dans une partie du cerveau. Signes : visage qui s'affaisse, faiblesse ou engourdissement d'un bras, difficulté à parler, troubles de la vue, mal de tête soudain très violent. C'est une urgence absolue : appelez immédiatement le 190 (SAMU) et notez l'heure du début des signes.",
            "A stroke is the interruption of blood flow to part of the brain. Signs: drooping face, weakness or numbness of an arm, difficulty speaking, vision problems, sudden very severe headache. It is an absolute emergency: call 190 (SAMU) immediately and note the time the signs started.",
            "السكتة الدماغية انقطاع تدفق الدم إلى جزء من الدماغ. العلامات: تدلي الوجه، ضعف أو خدر في ذراع، صعوبة في الكلام، اضطراب الرؤية، صداع مفاجئ شديد. حالة طارئة قصوى: اتصل فورًا بالرقم 190 (SAMU) وسجّل وقت بدء الأعراض."),

        // ---------------- Médicaments ----------------
        new Entree(List.of("paracetamol", "doliprane", "باراسيتامول"),
            "Le paracétamol soulage la douleur et fait baisser la fièvre. Respectez la dose et l'intervalle indiqués sur la notice ou par votre médecin, sans jamais dépasser la dose maximale par jour : un surdosage abîme le foie ; vérifiez aussi qu'un autre médicament ne contient pas déjà du paracétamol.",
            "Paracetamol relieves pain and lowers fever. Follow the dose and interval on the leaflet or from your doctor and never exceed the maximum daily dose: an overdose damages the liver; also check that another medicine does not already contain paracetamol.",
            "الباراسيتامول يخفف الألم ويخفض الحمى. التزم بالجرعة والفاصل الزمني في النشرة أو حسب طبيبك ولا تتجاوز الجرعة القصوى اليومية: الجرعة الزائدة تضر الكبد؛ وتأكد أن دواءً آخر لا يحتوي عليه أصلًا."),
        new Entree(List.of("aspirine", "aspirin", "اسبرين"),
            "L'aspirine à faible dose est prescrite pour fluidifier le sang et prévenir les accidents cardiaques ou les AVC ; à plus forte dose elle soulage douleur et fièvre. Elle peut irriter l'estomac et augmenter le risque de saignement : prenez-la pendant un repas, ne l'arrêtez pas sans avis médical si elle est prescrite pour le coeur, et ne la donnez pas à un enfant sans avis médical.",
            "Low-dose aspirin is prescribed to thin the blood and prevent heart attacks or strokes; at higher doses it relieves pain and fever. It can irritate the stomach and increase bleeding risk: take it with a meal, do not stop it without medical advice if prescribed for the heart, and do not give it to a child without medical advice.",
            "الأسبرين بجرعة منخفضة يوصف لتسييل الدم والوقاية من الجلطات؛ وبجرعة أعلى يخفف الألم والحمى. قد يهيج المعدة ويزيد خطر النزيف: تناوله أثناء الأكل ولا توقفه دون استشارة إن وُصف للقلب، ولا تعطه لطفل دون استشارة طبية."),
        new Entree(List.of("ibuprofene", "ibuprofen", "brufen", "ايبوبروفين"),
            "L'ibuprofène est un anti-inflammatoire qui soulage douleur, fièvre et inflammation. Prenez-le pendant un repas, à la dose la plus faible et le moins longtemps possible ; évitez-le en cas d'ulcère, de maladie des reins, d'asthme sensible aux anti-inflammatoires ou pendant la grossesse, sauf avis médical.",
            "Ibuprofen is an anti-inflammatory that relieves pain, fever and inflammation. Take it with a meal, at the lowest dose and for the shortest time; avoid it with an ulcer, kidney disease, asthma sensitive to anti-inflammatories or during pregnancy unless advised by a doctor.",
            "الإيبوبروفين مضاد التهاب يخفف الألم والحمى والالتهاب. تناوله أثناء الأكل بأقل جرعة ولأقصر مدة؛ تجنبه في حالات القرحة أو أمراض الكلى أو الربو الحساس لمضادات الالتهاب أو أثناء الحمل إلا بنصيحة الطبيب."),
        new Entree(List.of("bisoprolol", "bisoce", "بيسوبرولول"),
            "Le bisoprolol est un bêtabloquant : il ralentit le coeur et fait baisser la tension ; il est utilisé dans l'hypertension, l'insuffisance cardiaque et certains troubles du rythme. Ne l'arrêtez jamais brutalement ; signalez un pouls très lent, des vertiges ou une grande fatigue, et soyez prudent en cas d'asthme.",
            "Bisoprolol is a beta-blocker: it slows the heart and lowers blood pressure; it is used for hypertension, heart failure and some rhythm problems. Never stop it suddenly; report a very slow pulse, dizziness or great tiredness, and be careful if you have asthma.",
            "البيسوبرولول حاصر بيتا: يبطئ القلب ويخفض الضغط ويُستعمل في ارتفاع الضغط وفشل القلب وبعض اضطرابات النظم. لا توقفه فجأة؛ أبلغ عن نبض بطيء جدًا أو دوار أو تعب شديد، واحذر إن كنت مصابًا بالربو."),
        new Entree(List.of("ventoline", "salbutamol", "فنتولين"),
            "La Ventoline (salbutamol) est un bronchodilatateur de secours : elle ouvre rapidement les bronches lors d'une crise d'asthme ou d'un essoufflement. Utilisez-la selon la prescription ; si vous en avez besoin de plus en plus souvent, parlez-en à votre médecin car l'asthme est mal contrôlé ; des tremblements et un coeur qui bat vite sont possibles.",
            "Ventolin (salbutamol) is a rescue bronchodilator: it quickly opens the airways during an asthma attack or breathlessness. Use it as prescribed; if you need it more and more often, talk to your doctor because your asthma is poorly controlled; tremor and a fast heartbeat are possible.",
            "الفنتولين (سالبوتامول) موسّع للشعب الهوائية للطوارئ: يفتح الشعب بسرعة عند نوبة الربو أو ضيق التنفس. استعمله حسب الوصفة؛ إذا احتجته أكثر فأكثر فتحدث مع طبيبك لأن الربو غير مضبوط؛ قد يحدث رعشة وتسارع في القلب."),
        new Entree(List.of("metformine", "metformin", "ميتفورمين"),
            "La metformine est le traitement de première intention du diabète de type 2 : elle diminue la production de sucre par le foie. Prenez-la pendant les repas pour limiter les troubles digestifs ; prévenez votre médecin avant un examen avec produit de contraste, une intervention, en cas de vomissements ou diarrhée importants, ou de maladie des reins.",
            "Metformin is the first-line treatment for type 2 diabetes: it reduces sugar production by the liver. Take it with meals to limit digestive upset; tell your doctor before a scan with contrast dye, a procedure, in case of severe vomiting or diarrhea, or kidney disease.",
            "الميتفورمين العلاج الأول لسكري النوع الثاني: يقلل إنتاج الكبد للسكر. تناوله مع الوجبات لتخفيف اضطرابات الهضم؛ أخبر طبيبك قبل فحص بالصبغة أو عملية أو عند قيء أو إسهال شديد أو مرض في الكلى."),
        new Entree(List.of("amoxicilline", "amoxicillin", "clamoxyl", "اموكسيسيلين"),
            "L'amoxicilline est un antibiotique de la famille des pénicillines, utilisé contre certaines infections bactériennes ; il est inefficace contre les virus (rhume, grippe). Suivez la durée prescrite même si vous allez mieux et signalez toute allergie à la pénicilline ; une éruption cutanée ou un gonflement du visage nécessite une consultation urgente.",
            "Amoxicillin is a penicillin-type antibiotic used against some bacterial infections; it does not work against viruses (cold, flu). Complete the prescribed course even if you feel better and report any penicillin allergy; a skin rash or swelling of the face needs urgent medical attention.",
            "الأموكسيسيلين مضاد حيوي من عائلة البنسلين يُستعمل ضد بعض العدوى البكتيرية ولا يؤثر على الفيروسات (الزكام، الأنفلونزا). أتمم المدة الموصوفة حتى لو تحسنت وأبلغ عن أي حساسية للبنسلين؛ الطفح الجلدي أو تورم الوجه يتطلب استشارة عاجلة."),
        new Entree(List.of("omeprazole", "omeprazol", "اوميبرازول"),
            "L'oméprazole réduit l'acidité de l'estomac : il traite les brûlures d'estomac, le reflux et les ulcères. Il se prend en général le matin à jeun, avant le repas ; un usage prolongé doit être suivi par un médecin.",
            "Omeprazole reduces stomach acid: it treats heartburn, reflux and ulcers. It is usually taken in the morning before a meal; long-term use should be monitored by a doctor.",
            "الأوميبرازول يقلل حموضة المعدة: يعالج الحرقة والارتجاع والقرحة. يؤخذ عادة صباحًا قبل الأكل؛ والاستعمال الطويل يجب أن يتابعه طبيب."),
        new Entree(List.of("loratadine", "clarityne", "لوراتادين"),
            "La loratadine est un antihistaminique contre les symptômes d'allergie (rhume des foins, urticaire), avec peu de somnolence. Respectez la dose de la notice ; demandez conseil à un pharmacien en cas de grossesse, d'allaitement ou de maladie du foie.",
            "Loratadine is an antihistamine for allergy symptoms (hay fever, hives) with little drowsiness. Follow the leaflet dose; ask a pharmacist for advice if pregnant, breastfeeding or with liver disease.",
            "اللوراتادين مضاد للهيستامين لأعراض الحساسية (حمى القش، الشرى) مع نعاس قليل. التزم بالجرعة في النشرة؛ واسأل الصيدلي في حالة الحمل أو الرضاعة أو أمراض الكبد."),
        new Entree(List.of("atorvastatine", "atorvastatin", "tahor", "اتورفاستاتين"),
            "L'atorvastatine est une statine qui diminue le cholestérol et le risque cardiovasculaire. Prenez-la à heure régulière, signalez des douleurs musculaires inexpliquées, évitez le pamplemousse en grande quantité et ne l'arrêtez pas sans avis médical.",
            "Atorvastatin is a statin that lowers cholesterol and cardiovascular risk. Take it at a regular time, report unexplained muscle pain, avoid large amounts of grapefruit and do not stop it without medical advice.",
            "الأتورفاستاتين دواء ستاتين يخفض الكوليسترول وخطر أمراض القلب والأوعية. تناوله في وقت منتظم وأبلغ عن آلام عضلية غير مفسرة وتجنب الإكثار من الجريب فروت ولا توقفه دون استشارة طبية.")
    );

    static Entree chercher(String messageNormalise) {
        for (Entree e : ENTREES)
            for (String c : e.cles())
                if (messageNormalise.contains(c)) return e;
        return null;
    }

    static String texte(Entree e, String lang) { return lang.equals("ar") ? e.ar() : lang.equals("en") ? e.en() : e.fr(); }

    static String avertissement(String lang) {
        return lang.equals("ar") ? "معلومة عامة: لا تغني عن رأي الطبيب أو الصيدلي."
             : lang.equals("en") ? "General information: it does not replace the advice of a doctor or pharmacist."
             : "Information générale : elle ne remplace pas l'avis d'un médecin ou d'un pharmacien.";
    }
}
