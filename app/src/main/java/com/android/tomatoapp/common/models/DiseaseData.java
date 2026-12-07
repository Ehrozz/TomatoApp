package com.android.tomatoapp.common.models;

import java.util.HashMap;

public class DiseaseData {

    private static final HashMap<String, DiseaseInfo> diseaseMap = new HashMap<>();

    public static final String TREATMENT_DISCLAIMER =
        "This is general guidance, not a substitute for professional advice. Results vary with "
      + "weather, pathogen strain and local pesticide resistance. Consult your municipal "
      + "agriculturist, the DA/BPI office or a licensed agronomist before treating, especially "
      + "before applying any pesticide. Use only FPA-registered products, follow the label "
      + "(dose, pre-harvest interval, protective gear), and rotate products.";

    // Constructor order: description, cause, prevention, cure, type, symptoms, pestDescription
    static {

        diseaseMap.put("Healthy Tomato", new DiseaseInfo(
                "This tomato fruit shows no visible signs of disease and may be ripe or unripe. Harvest timing depends on the fruit's ripeness.",
                "No disease-causing pathogen present.",
                "• Maintain good farming practices\n" +
                        "• Ensure proper irrigation, spacing, and nutrition\n" +
                        "• Regularly monitor for early signs of pests or diseases",
                "No treatment needed. Continue with preventive care and monitoring.",
                "None",
                "No symptoms present. Plant is vigorous, leaves are green, stems strong, and fruits developing normally.",
                "No pests present."
        ));

        // Leaf-only healthy result. Not listed in the information guide.
        diseaseMap.put("Healthy Tomato Leaf", new DiseaseInfo(
                "This tomato leaf shows no visible signs of disease.",
                "No disease-causing pathogen present.",
                "• Maintain good farming practices\n" +
                        "• Ensure proper irrigation, spacing, and nutrition\n" +
                        "• Regularly monitor leaves for early signs of pests or diseases",
                "No treatment needed. Continue with preventive care and monitoring.",
                "None",
                "No symptoms present. The leaf is green, with no spots, yellowing, curling, or mold.",
                "No pests present."
        ));

        diseaseMap.put("Tomato Leaf Curl Virus (TLCV)", new DiseaseInfo(
                "TYLCV-infected tomato plants show stunted growth, yellowing and upward curling of young leaves, reduced flowering, and poor fruit set. Severe infections can cause major yield loss.",
                "Viral disease transmitted primarily by whiteflies (Bemisia tabaci). Use certified, virus-tested seed and transplants; seed transmission is not the main route of field spread.",
                "• Control whiteflies from transplanting onward\n" +
                        "• Use insect-proof netting, reflective mulch, and yellow sticky traps\n" +
                        "• Remove and destroy virus-infected plants early\n" +
                        "• Manage weeds and volunteer tomato plants\n" +
                        "• Use resistant or tolerant varieties where available\n" +
                        "• Prefer seedling protection under nets before field planting",
                "No pesticide cures TYLCV in an already infected plant.\n\n"
                        + "What to do:\n"
                        + "1) Check leaf undersides for whitefly adults and nymphs.\n"
                        + "2) Remove and destroy plants confirmed to have TYLCV (virus stays in those plants even if whiteflies are reduced).\n"
                        + "3) Place yellow sticky traps to monitor whiteflies.\n"
                        + "4) Use insect-proof netting and resistant/tolerant varieties when available.\n\n"
                        + "Chemical options (vector control only — FPA-registered products sold in the Philippines, tomato + whitefly on the label):\n"
                        + "• Neonicotinoid or IGR products labeled for whitefly on tomato (e.g. imidacloprid or thiamethoxam formulations available locally); use sparingly and rotate IRAC groups because whitefly resistance is common.\n"
                        + "• Agrimek 1.8 EC (abamectin) only if whitefly is listed on the current Philippine tomato label.\n\n"
                        + "How to apply an approved insecticide:\n"
                        + "1) Mix at the dosage and water volume on the product label.\n"
                        + "2) Spray leaf undersides thoroughly if the label directs foliar coverage.\n"
                        + "3) Follow the label interval, maximum sprays, and pre-harvest interval (PHI).\n"
                        + "4) Rotate modes of action; do not rely on one neonics product alone.",
                "Virus (spread by whitefly)",
                "• Young leaves curl upward or inward\n" +
                        "• Leaf distortion, crinkling, or leathery texture\n" +
                        "• Yellowing, especially along veins\n" +
                        "• Stunted growth and reduced branching\n" +
                        "• Flower drop and poor fruit set\n" +
                        "• Reduced yield in severe cases",
                "Whitefly (Bemisia tabaci) → Small sap-sucking insect with powdery white wings. It feeds on leaf undersides and is the main vector of tomato yellow leaf curl virus."
        ).withNoTreatment());

        diseaseMap.put("Tomato Yellow Leaf Curl Virus (TYLCV)",
                diseaseMap.get("Tomato Leaf Curl Virus (TLCV)"));

        diseaseMap.put("Bacterial Spot (Xanthomonas spp.)", new DiseaseInfo(
                "A bacterial disease causing dark leaf spots, leaf yellowing and drop, and lesions or scabby spots on tomato fruit.",
                "Xanthomonas bacteria spread through infected seed or transplants, rain splash, contaminated tools, hands, and wet foliage.",
                "• Use certified disease-free seed and transplants\n" +
                        "• Avoid overhead irrigation and avoid working in wet foliage\n" +
                        "• Remove infected debris and practice crop rotation\n" +
                        "• Disinfect tools and maintain good plant spacing\n" +
                        "• Use resistant varieties where available",
                "No product cures existing bacterial-spot lesions. Focus on sanitation and suppressing further spread.\n\n"
                        + "Chemical options (bactericide — FPA-registered products available in the Philippines):\n"
                        + "• Copper hydroxide, copper oxychloride, or other FPA-registered copper bactericides that list bacterial spot on tomato.\n"
                        + "• Where copper-tolerant strains are a concern, pair copper with mancozeb only if both are labeled for that use.\n"
                        + "• Do not use fungicides or caterpillar insecticides for bacterial spot.\n\n"
                        + "How to apply:\n"
                        + "1) Remove severely infected leaves only when foliage is dry.\n"
                        + "2) Wash hands/tools after handling infected plants before touching healthy plants.\n"
                        + "3) Choose a copper product that lists bacterial spot on tomato.\n"
                        + "4) Mix exactly at the label rate — do not increase concentration.\n"
                        + "5) Spray leaves evenly, including undersides if the label says so; avoid strong wind.\n"
                        + "6) Keep foliage as dry as practical with irrigation management.\n\n"
                        + "Copper helps prevent/suppress spread but will not eliminate badly infected leaves.",
                "Bacteria",
                "Small water-soaked spots that become dark brown or black, often with yellow halos; leaf yellowing and drop; raised, scabby, or cracked fruit lesions.",
                "Xanthomonas spp. → Bacteria favored by warm, wet conditions and spread by splashing water, contaminated tools, and infected planting material."
        ));

        diseaseMap.put("Leaf Mold (Passalora fulva)", new DiseaseInfo(
                "A fungal disease that mainly affects tomato leaves under humid, poorly ventilated conditions, especially in protected or densely planted crops.",
                "Passalora fulva spores spread through air currents, water splash, infected leaf debris, and contaminated seed or transplants.",
                "• Improve airflow and reduce humidity\n" +
                        "• Space and prune plants appropriately\n" +
                        "• Avoid wetting foliage during irrigation\n" +
                        "• Remove infected leaves and crop debris\n" +
                        "• Use resistant varieties where available",
                "Humidity and airflow control are the main treatment. Fungicides protect healthy tissue but do not restore already infected leaves.\n\n"
                        + "Chemical options (fungicide — FPA-registered, tomato + leaf mold on the Philippine label):\n"
                        + "• Chlorothalonil or mancozeb protectants when the current local tomato label lists leaf mold.\n"
                        + "• Other FPA-registered fungicides only when leaf mold is explicitly listed for tomato.\n\n"
                        + "How to apply:\n"
                        + "1) Remove infected leaves and space plants for airflow.\n"
                        + "2) Reduce humidity and avoid wetting foliage.\n"
                        + "3) Choose a registered fungicide that lists leaf mold on tomato.\n"
                        + "4) Mix at the stated label rate and apply evenly on foliage.\n"
                        + "5) Repeat only at the label spray interval; clean protected houses if used.\n\n"
                        + "Always follow the product label for dose, PHI, and protective gear.",
                "Fungus",
                "Pale yellow spots on the upper leaf surface with olive-green to brown fungal growth on the underside; severely affected leaves may yellow, dry, and drop.",
                "Passalora fulva → Fungus favored by high humidity, persistent leaf wetness, and poor airflow."
        ));
                diseaseMap.put("Spider Mites (Tetranychus urticae)", new DiseaseInfo(
                "Tiny sap-feeding pests that can weaken tomato plants and cause bronzing or leaf loss.",
                "Tetranychus urticae populations increase in hot, dry weather and spread on plants, tools, and clothing.",
                "• Monitor leaf undersides regularly\n" +
                        "• Reduce dust and maintain adequate irrigation\n" +
                        "• Conserve predatory mites and other beneficial insects\n" +
                        "• Remove heavily infested leaves",
                "Spray the leaf undersides with a strong stream of water to knock mites down. Insecticidal soap "
                        + "or neem/horticultural oil works with thorough underside coverage, repeated as the label "
                        + "directs. For heavy infestations use a miticide registered for tomato and rotate modes of "
                        + "action. Avoid broad-spectrum insecticides, which kill predatory mites and can make outbreaks worse.",
                "Mite",
                "Fine stippling, yellowing or bronzing, webbing under leaves, leaf curling, and premature leaf drop.",
                "Tetranychus urticae → very small mites found mostly on leaf undersides, favored by heat and dry conditions."
        ));

        diseaseMap.put("Tomato Mosaic Virus (ToMV)", new DiseaseInfo(
                "A persistent viral disease that can reduce tomato growth, leaf quality, and fruit yield.",
                "Tomato mosaic virus spreads through infected seed, plant sap, hands, tools, and plant contact.",
                "• Use certified seed and resistant varieties\n" +
                        "• Wash hands and disinfect tools frequently\n" +
                        "• Remove infected plants and crop debris\n" +
                        "• Wash hands with soap after handling tobacco and before touching plants; disinfect tools with a bleach solution",
                "There is no cure for an infected plant. Remove and destroy infected plants (do not compost "
                        + "them), then disinfect tools and wash hands. Plant resistant varieties in the next crop.",
                "Virus",
                "Mottled light and dark green leaves, leaf distortion, stunting, uneven fruit ripening, and reduced fruit quality.",
                "Tomato mosaic virus → stable virus spread mechanically through sap, seed, tools, and handling."
        ).withNoTreatment());

        diseaseMap.put("Early Blight (Alternaria solani)", new DiseaseInfo(
                "A fungal disease of tomato and potato caused by Alternaria solani. Infection usually starts on older leaves near the ground and can affect leaves, stems, and fruits.",
                "Soilborne fungus that thrives in warm, humid, wet conditions. Spreads by wind, rain splash, contaminated tools, and crop debris.",
                "• Rotate crops for 2–3 years\n" +
                        "• Remove infected debris\n" +
                        "• Avoid overhead irrigation\n" +
                        "• Use resistant varieties\n" +
                        "• Apply mulch to reduce soil splash\n" +
                        "• Start protectant sprays at first symptoms or when weather favors disease",
                "Remove infected lower leaves, clean fallen debris, and keep foliage as dry as practical.\n\n"
                        + "Chemical options (fungicide — FPA-registered products sold in the Philippines; tomato + early blight on the label):\n"
                        + "• Protectants first: chlorothalonil or mancozeb (and copper where labeled).\n"
                        + "• Amistar 25 SC (azoxystrobin, FRAC 11) when early blight is listed on the local tomato label.\n"
                        + "• Score 250 EC (difenoconazole, FRAC 3) when early blight is listed on the local tomato label.\n"
                        + "• Rotate FRAC groups. Do not repeat Group 11 or Group 3 without a resistance plan.\n\n"
                        + "How to apply:\n"
                        + "1) Confirm early blight risk (rain, long leaf wetness) and remove severely blighted leaves.\n"
                        + "2) Choose an FPA-registered product labeled for tomato early blight.\n"
                        + "3) Mix exactly as that product's Philippine label states.\n"
                        + "4) Spray leaves and protected plant parts evenly for full coverage.\n"
                        + "5) Repeat only at the label interval and respect the maximum number of applications and PHI.\n\n"
                        + "Fungicides slow spread best when started at first spots and combined with sanitation, mulching, and rotation.",
                "Fungus",
                "Leaves: Small dark spots with concentric rings → yellowing → premature drop.\n" +
                        "Stems: Dark, sunken lesions, can cause collar rot.\n" +
                        "Fruits: Sunken dark spots near stem end with concentric rings.",
                "Alternaria solani → soilborne fungus surviving in debris, spreads by rain splash, wind, and contaminated tools."
        ));

        diseaseMap.put("Anthracnose (Colletotrichum spp.)", new DiseaseInfo(
                "A fungal disease that mainly affects ripening tomato fruits, causing sunken, dark lesions and fruit rot.",
                "Caused by Colletotrichum spp. Spores spread mainly by rain splash and overhead irrigation; infected fruit and crop debris are important sources of inoculum.",
                "• Remove infected and fallen fruit promptly\n" +
                        "• Keep fruit off the soil with mulch\n" +
                        "• Avoid overhead irrigation\n" +
                        "• Harvest ripe fruit promptly and observe each product's PHI\n" +
                        "• Practice crop rotation and remove debris",
                "Fungicides protect healthy fruit better than they treat fruit that is already rotting. Existing sunken lesions will not heal.\n\n"
                        + "Chemical options (fungicide — FPA-registered products available in the Philippines):\n"
                        + "• Preventive protectants with chlorothalonil or mancozeb when labeled for tomato anthracnose.\n"
                        + "• Amistar 25 SC (azoxystrobin) or Score 250 EC (difenoconazole) only when anthracnose is on the current Philippine tomato label.\n\n"
                        + "How to apply:\n"
                        + "1) Inspect fruits; remove severely infected and fallen fruit; clean debris.\n"
                        + "2) Choose a fungicide that lists anthracnose on its tomato label.\n"
                        + "3) Mix with water at the dosage stated on that label.\n"
                        + "4) Apply as a foliar/fruit spray if the label states foliar use; cover protected parts evenly.\n"
                        + "5) Repeat only at the label spray interval; respect pre-harvest interval on ripening fruit.\n\n"
                        + "Sanitation, mulching, and prompt harvest remain essential controls.",
                "Fungus",
                "Fruits: Small, sunken, dark lesions that may enlarge; salmon-colored spore masses may appear under wet conditions.\n" +
                        "Leaves: Less commonly, irregular necrotic spots and yellowing.\n" +
                        "Stems: Elongated dark lesions may occur.",
                "Colletotrichum spp. → Fungus that infects ripening fruit, survives in crop debris, and spreads mainly by splashing water."
        ));

        diseaseMap.put("Blossom End Rot", new DiseaseInfo(
                "A non-infectious physiological disorder causing a dark, sunken lesion at the blossom end of the fruit.",
                "Inconsistent water supply and poor calcium movement to developing fruit, often worsened by root stress.",
                "• Keep soil moisture even with mulch and regular irrigation\n" +
                        "• Avoid root damage and excessive nitrogen\n" +
                        "• Maintain balanced soil fertility\n" +
                        "• Do not rely on calcium sprays; consistent watering is the proven fix",
                "This is a physiological disorder, not an infection, so fungicides and insecticides do not "
                        + "help. Remove affected fruit and keep soil moisture steady. Mulch, avoid root damage, and avoid "
                        + "excess nitrogen. Affected fruit will not recover. Fixing watering protects new fruit. "
                        + "A soil test shows whether calcium is truly low.",
                "None",
                "Brown or black, firm, sunken lesion on the blossom end that may enlarge as the fruit develops.",
                "No pest causes this physiological disorder."
        ));

        diseaseMap.put("Late Blight (Phytophthora infestans)", new DiseaseInfo(
                "A highly destructive oomycete disease that can spread rapidly under cool, wet conditions and cause severe tomato yield loss if not managed early.",
                "Caused by Phytophthora infestans, an oomycete (water mold). It spreads rapidly through airborne spores during cool, humid, wet weather and can survive on infected plant material.",
                "• Use resistant varieties where available\n" +
                        "• Improve drainage and avoid overhead irrigation\n" +
                        "• Monitor frequently during cool, wet periods\n" +
                        "• Remove and destroy infected plants and volunteer tomato or potato plants\n" +
                        "• Begin a protectant fungicide program before favorable disease weather or at the first sign, following the label",
                "Late blight can spread very rapidly under favorable conditions. Fungicides protect healthy tissue but do not cure infected plants, so act early.\n\n"
                        + "Chemical options (FPA-registered products sold in the Philippines; tomato + late blight on the label):\n"
                        + "• Protectants: chlorothalonil or mancozeb.\n"
                        + "• Metalaxyl + mancozeb formulations (e.g. Ridomil Gold MZ-type products) only when late blight is listed and local resistance risk is considered.\n"
                        + "• Rotate FRAC groups; metalaxyl resistance is a known concern.\n\n"
                        + "Remove severely infected plants, avoid working in wet foliage, and notify neighboring growers or the local agriculture office promptly.",
                "Oomycete (fungus-like)",
                "Leaves: Large, irregular, water-soaked lesions that become dark brown or black; white mold-like growth may appear on the leaf underside.\n" +
                        "Stems: Dark brown to black lesions that may girdle stems.\n" +
                        "Fruits: Brown, water-soaked lesions that can develop white mold-like growth under humid conditions.",
                "Phytophthora infestans → Oomycete spread by wind and rain splash; favored by cool, humid, wet weather and can infect tomato and potato."
        ));

        diseaseMap.put("Fruit Cracking", new DiseaseInfo(
                "A non-infectious physiological disorder in which tomato skin splits as fruit expands.",
                "Rapid fruit expansion after irregular watering, high humidity, or sudden changes in moisture.",
                "• Keep soil moisture consistent\n" +
                        "• Mulch and avoid severe pruning\n" +
                        "• Harvest promptly when fruit reaches maturity",
                "This is a physiological disorder with no treatment for cracked fruit. Harvest cracked fruit "
                        + "promptly to avoid rot and remove badly damaged ones. Keep irrigation steady, mulch, and "
                        + "harvest at the mature stage before heavy rain.",
                "None",
                "Radial cracks from the stem end or concentric cracks around the shoulder, often exposing inner tissue.",
                "No pest causes this disorder, though exposed fruit can attract secondary pests."
        ));

        diseaseMap.put("Sun Scald", new DiseaseInfo(
                "A non-infectious physiological disorder caused by excessive direct sunlight on exposed tomato fruit.",
                "Fruit is exposed after defoliation, pruning, disease, or weak canopy cover during hot bright weather.",
                "• Maintain healthy foliage and avoid excessive pruning\n" +
                        "• Provide shade during extreme heat\n" +
                        "• Maintain adequate soil moisture",
                "This is a physiological disorder with no treatment for scalded fruit. Remove badly damaged "
                        + "fruit. Protect developing fruit by keeping leaf cover and using shade net during extreme "
                        + "heat. Avoid heavy pruning.",
                "None",
                "Pale yellow or white, firm patch on the sun-facing side that may become papery or necrotic.",
                "No pest causes this physiological disorder."
        ));

        diseaseMap.put("Blotchy Ripening", new DiseaseInfo(
                "A non-infectious physiological disorder in which tomato fruit colors unevenly, leaving yellow or green patches that stay firm.",
                "Hot weather, water stress, or low potassium while the fruit is coloring. No pathogen is involved.",
                "• Keep soil moisture even and mulch the bed\n" +
                        "• Shade plants during extreme heat\n" +
                        "• Use a balanced fertilizer and avoid heavy nitrogen",
                "Affected patches will not even out. Use the fruit soon, or discard fruit you will not use. "
                        + "Verify the flesh before use. A soil test shows whether potassium is low. "
                        + "Keep later fruit shaded and water the bed evenly.",
                "None",
                "Yellow, orange, or green patches on fruit that is otherwise coloring. The patches often stay hard.",
                "No pest causes this physiological disorder."
        ));

        // Internal result for a rotten fruit with no condition named.
        // Not listed in the information guide.
        diseaseMap.put("Rotten Fruit", new DiseaseInfo(
                "The fruit is rotten. Discard it, or use it after trimming only if you verify the flesh yourself.",
                "The fruit is rotten.",
                "• Remove rotten fruit from the plant\n" +
                        "• Keep fruit off the soil\n" +
                        "• Check new fruit often",
                "Discard the fruit, or use it after trimming only if you verify the flesh yourself.",
                "None",
                "Soft, sunken, or broken-down tissue.",
                "No pest is named for this result."
        ));

        // Internal result when ripeness is confident and the condition verdict is not.
        // Not listed in the information guide.
        diseaseMap.put("Condition Unconfirmed", new DiseaseInfo(
                "A tomato fruit was detected, but the condition could not be confirmed.",
                "The condition model did not reach a confident verdict.",
                "• Retake a close, well-lit photo of the affected area\n" +
                        "• Keep the fruit in the frame\n" +
                        "• Check the fruit again after it colors",
                "The condition could not be confirmed. Retake a close, well-lit photo of the affected area.",
                "None",
                "The scan did not confirm a condition on this fruit.",
                "No specific cause was identified."
        ));

        diseaseMap.put("Fruit Worm (Fruit Borer)", new DiseaseInfo(
                "Fruit-feeding caterpillars bore into tomato fruit and damage the flesh and seeds.",
                "Larvae of several moth species, including Helicoverpa and other fruit-feeding caterpillars, may feed on flowers, leaves, and developing fruit.",
                "• Scout flowers and fruit regularly\n" +
                        "• Remove damaged fruit and crop debris\n" +
                        "• Hand-pick larvae and egg masses when practical\n" +
                        "• Use netting or biological controls where practical",
                "Once larvae are inside fruit, most sprays cannot reach them — act early.\n\n"
                        + "Organic / biological:\n"
                        + "• Hand-pick larvae and remove damaged fruit.\n"
                        + "• Bacillus thuringiensis (Bt) on young larvae to foliage, flowers, and fruit as labeled.\n\n"
                        + "Chemical options (insecticide — FPA-registered in the Philippines; tomato + target caterpillar on the label):\n"
                        + "• Proclaim Opti 5 WG (emamectin benzoate, IRAC 6) for susceptible caterpillar pests.\n"
                        + "• Match 050 EC (lufenuron, IGR) when the target larva is listed.\n"
                        + "• Other FPA-registered caterpillar insecticides sold locally, with IRAC rotation.\n\n"
                        + "How to apply:\n"
                        + "1) Scout and remove damaged fruit/larvae first.\n"
                        + "2) Mix the chosen product at the label rate and water volume.\n"
                        + "3) Cover foliage, flowers, and fruit as the label directs.\n"
                        + "4) Follow spray interval, maximum applications, and pre-harvest interval.\n"
                        + "5) Rotate modes of action; do not use the same IRAC group repeatedly.",
                "Caterpillar",
                "Small entry holes, frass near the opening, internal feeding tunnels, and rotting fruit.",
                "Fruit-boring caterpillar → Moth larva that feeds inside tomato fruit and may leave dark droppings near entry holes."
        ));

        // TODO verify wording with advisers
        diseaseMap.put("Lady Beetle", new DiseaseInfo(
                "Many lady beetles are beneficial predators that eat aphids and other small pests. A few leaf-feeding species (Epilachna / 'peste ng talong') chew tomato leaves and can reduce yield if numbers are high.",
                "Adults and larvae of lady beetles; predatory species hunt aphids, while Epilachna beetles feed on foliage.",
                "• Watch plants weekly and identify the species before spraying\n" +
                        "• Conserve predatory lady beetles; avoid unnecessary insecticide\n" +
                        "• Hand-pick leaf-feeding beetles and larvae early in the morning\n" +
                        "• Keep weeds down around the plot",
                "Identify the species first. Do not spray predatory lady beetles, which protect your crop "
                        + "from aphids. For leaf-feeding Epilachna beetles, hand-pick adults, larvae and egg clusters "
                        + "early. Use a registered insecticide only if damage continues.",
                "Insect",
                "• Predatory species: round, spotted beetles hunting aphids on leaves\n" +
                        "• Leaf-feeding Epilachna: skeletonized leaves, holes, and yellowing\n" +
                        "• Larvae may be spiny and clustered on the underside of leaves",
                "Lady beetle → most are helpful aphid predators; Epilachna species chew tomato leaves and should be controlled by hand-picking first."
        ));

        diseaseMap.put("Whiteflies (Bemisia tabaci)", new DiseaseInfo(
                "Tiny white sap-sucking insects that cluster on the underside of tomato leaves. Heavy feeding weakens plants and they spread tomato leaf curl virus (TLCV/TYLCV), a major problem in Philippine tomato farms.",
                "Bemisia tabaci (silverleaf/whitefly). Populations explode in hot, dry weather and on weedy or crowded plantings.",
                "• Use yellow sticky traps and reflective mulch from seedling stage\n" +
                        "• Cover seedlings with insect-proof netting\n" +
                        "• Remove heavily infested and virus-infected plants\n" +
                        "• Avoid planting near infested tomato, eggplant, or tobacco\n" +
                        "• Manage weeds that host whiteflies",
                "Organic / cultural first:\n"
                        + "• Yellow sticky traps; insect-proof nets on seedlings; reflective mulch.\n"
                        + "• Insecticidal soap or neem/horticultural oil on leaf undersides for light infestations.\n"
                        + "• Remove virus-infected plants early — insecticides cannot reverse virus damage.\n\n"
                        + "Chemical options (insecticide — FPA-registered products sold in the Philippines; tomato + whitefly on the label):\n"
                        + "• Local whitefly products such as imidacloprid or thiamethoxam formulations when labeled for tomato; use sparingly and rotate IRAC groups.\n"
                        + "• Agrimek 1.8 EC (abamectin) only if whitefly is a listed tomato target.\n\n"
                        + "How to apply:\n"
                        + "1) Confirm whiteflies on leaf undersides.\n"
                        + "2) Mix at the label dosage and spray undersides if directed.\n"
                        + "3) Follow interval, maximum sprays, and PHI.\n"
                        + "4) Rotate IRAC groups; avoid repeated neonics alone.",
                "Insect",
                "• Clouds of tiny white insects when leaves are shaken\n" +
                        "• Sticky honeydew and sooty mold on leaves\n" +
                        "• Upward leaf curl, yellowing, and stunting if virus is present",
                "Bemisia tabaci → small white-winged fly on leaf undersides; a key vector of tomato leaf curl virus."
        ));

        diseaseMap.put("Aphids", new DiseaseInfo(
                "Soft-bodied sap suckers that colonize tender shoots, flower clusters, and the underside of young tomato leaves. They stunt growth and can spread plant viruses.",
                "Aphid colonies (often green or black) build up quickly in cool, lush growth and on weedy borders.",
                "• Check shoot tips and leaf undersides twice a week\n" +
                        "• Conserve lady beetles, hoverflies, and lacewings\n" +
                        "• Remove heavily infested shoots and nearby weeds\n" +
                        "• Avoid excess nitrogen that produces very soft growth",
                "Wash colonies off with a strong water spray, or use insecticidal soap or neem oil with good "
                        + "coverage. Conserve lady beetles, hoverflies and lacewings. Use a registered insecticide only "
                        + "if colonies keep returning, and avoid broad-spectrum products that remove natural enemies.",
                "Insect",
                "• Clusters of small green, yellow, or black insects on tender parts\n" +
                        "• Curled, sticky, or yellowing young leaves\n" +
                        "• Ants often attend the colonies for honeydew",
                "Aphids → soft-bodied sap feeders that cluster on young growth and may transmit viruses."
        ));

        diseaseMap.put("Flea Beetles", new DiseaseInfo(
                "Small jumping beetles that chew many tiny round holes in tomato leaves, especially on seedlings and young transplants. Severe feeding slows establishment in the field.",
                "Adult flea beetles hide in weeds and crop debris and jump when disturbed; they are most damaging in dry weather on young plants.",
                "• Use seedling trays or netting until plants are well established\n" +
                        "• Keep the plot and nearby weeds clean\n" +
                        "• Water and mulch to help plants outgrow early damage\n" +
                        "• Scout early in the morning when beetles are less active",
                "Protect seedlings and young transplants with netting or row covers. Keep weeds down. If "
                        + "feeding is heavy on young plants, a registered insecticide can be used on seedlings. "
                        + "Established plants usually tolerate light damage.",
                "Insect",
                "• Numerous small round 'shot-hole' feeding marks on leaves\n" +
                        "• Tiny dark beetles that jump when the plant is touched\n" +
                        "• Seedlings may look ragged or delayed",
                "Flea beetle → small jumping leaf beetle; worst on seedlings and newly transplanted tomatoes."
        ));

        diseaseMap.put("Leaf Miner", new DiseaseInfo(
                "Tiny fly larvae tunnel inside tomato leaves, leaving winding white or silvery trails. Heavy mining reduces leaf area and can stress plants in the hot season.",
                "Larvae of leaf-mining flies (Liriomyza spp.) feed between the upper and lower leaf surfaces. Adults are small flies that lay eggs in leaves.",
                "• Remove and destroy mined leaves while larvae are still inside\n" +
                        "• Avoid spraying that kills beneficial parasites\n" +
                        "• Do not plant next to recently infested plots\n" +
                        "• Keep plants vigorous with balanced fertilizer and water",
                "Remove and destroy badly mined leaves. Protect parasitic wasps that naturally control miners, "
                        + "so avoid broad-spectrum sprays. If damage continues, use a registered insecticide that "
                        + "reaches larvae inside the leaf, rotate products, and observe the pre-harvest interval.",
                "Insect",
                "• Serpentine white or silvery trails on leaves\n" +
                        "• Mines later turn brown and leaves may dry\n" +
                        "• Small maggots inside the leaf if a mine is opened",
                "Leaf miner → fly larva that tunnels inside the leaf, leaving winding mines."
        ));

        diseaseMap.put("Melon Fly", new DiseaseInfo(
                "A fruit fly that stings developing tomato fruit and lays eggs inside. Maggots feed in the flesh, causing rot, premature fruit drop, and unmarketable harvests.",
                "Adult melon flies (Zeugodacus cucurbitae, formerly Bactrocera cucurbitae) and related fruit flies puncture fruit to lay eggs; larvae develop inside the fruit.",
                "• Bag young fruits with paper or fine mesh where practical\n" +
                        "• Collect and destroy fallen and infested fruit daily\n" +
                        "• Use protein bait or lure traps around the field\n" +
                        "• Harvest promptly; do not leave ripe fruit on the plant",
                "Maggots inside fruit cannot be treated effectively. Remove and destroy infested fruit by deep burial or sealing it in a bag. Protect remaining fruit with bagging and traps using protein bait or lures. Use bait sprays only when the product is FPA-registered for the intended use and follow the label exactly.",
                "Insect",
                "Tiny puncture marks or soft spots on fruit; fruit that yellows, rots, or drops early; white maggots in the flesh when fruit is cut.",
                "Melon fly → Fruit fly that lays eggs in tomato fruit; larvae feed inside and spoil the harvest."
        ));

        diseaseMap.put("Worms", new DiseaseInfo(
                "Moth larvae (fruitworms, armyworms, hornworms, and leaf-feeding caterpillars) chew tomato leaves, flowers, and fruit. Fruit borers hide inside the fruit and cause rotting.",
                "Eggs are laid on leaves or near flowers; larvae feed at night or inside fruit. Outbreaks often follow flowering and fruit set.",
                "• Scout leaves, flowers, and fruit at least twice a week\n" +
                        "• Hand-pick larvae and egg masses in the morning\n" +
                        "• Remove damaged fruit so larvae cannot finish development\n" +
                        "• Encourage birds and beneficial wasps; avoid blanket spraying",
                "Organic / biological first:\n"
                        + "• Hand-pick larvae and egg masses in the morning.\n"
                        + "• Bt (Bacillus thuringiensis) on young caterpillars to foliage, flowers, and fruit as labeled.\n\n"
                        + "Chemical options (insecticide — FPA-registered in the Philippines; tomato + target caterpillar on the label):\n"
                        + "• Proclaim Opti 5 WG (emamectin benzoate, IRAC 6) for susceptible caterpillars.\n"
                        + "• Match 050 EC (lufenuron, IGR) when the target larva is listed.\n"
                        + "• Other FPA-registered caterpillar products sold locally, with IRAC rotation.\n\n"
                        + "How to apply:\n"
                        + "1) Scout and remove larvae/damaged fruit before spraying.\n"
                        + "2) Mix at the exact label rate.\n"
                        + "3) Cover foliage, flowers, and fruit as directed.\n"
                        + "4) Follow interval, max applications, and PHI.\n"
                        + "5) Rotate IRAC groups; older larvae and borers inside fruit are harder to control.",
                "Insect",
                "• Chewed leaves, missing growing tips, or holes in fruit\n" +
                        "• Dark droppings (frass) on leaves or near fruit openings\n" +
                        "• Caterpillars on foliage or hidden inside fruit",
                "Caterpillar → moth larva that chews leaves or bores into tomato fruit; look for frass and entry holes."
        ));
    }

    public static String findFullName(String name) {
        if (name == null) return null;
        String n = name.trim().toLowerCase();
        for (String key : diseaseMap.keySet()) {
            String k = key.toLowerCase();
            if (k.equals(n) || k.startsWith(n + " (")) return key;
        }
        return null;
    }

    public static DiseaseInfo getDiseaseInfo(String diseaseName) {
        return diseaseMap.get(diseaseName);
    }
}