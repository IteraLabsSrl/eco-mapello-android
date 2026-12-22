package io.iteralabs.ecocalendario;

/** Only map a confident top prediction to a search term. Never infer a material or bin. */
final class CameraGuide {
    private CameraGuide() {}

    static String recognize(MobileNet.Prediction prediction, WasteHead objects) {
        if (!Double.isFinite(prediction.probability())) return null;
        String generic = query(prediction);
        if (generic != null) return generic;
        // A confident ImageNet animal prediction should not be reinterpreted as packaging.
        if (prediction.index() <= 398 && prediction.probability() >= 0.55) return null;
        return objects.query(prediction.features());
    }

    // Uniform, very dark or low-detail test patterns have too few occupied luminance levels.
    static boolean hasDetail(int[] pixels) {
        int[] counts = new int[256];
        int occupied = 0;
        int minimum = Math.max(1,pixels.length/1000);
        for (int p : pixels) {
            int luma = (((p >>> 16) & 255) + 2 * ((p >>> 8) & 255) + (p & 255)) / 4;
            if (++counts[luma] == minimum && ++occupied >= 32) return true;
        }
        return false;
    }

    static String query(MobileNet.Prediction prediction) {
        if (!(prediction.probability() >= 0.80)) return null;
        // ImageNetLabels.txt, including the background class at index zero.
        return switch (prediction.index()) {
            case 400, 401, 446, 475, 502, 569, 579, 611, 615, 639, 640, 656, 698,
                 736, 835, 842, 843, 870 -> "abbigliamento";
            case 435 -> "asciugamani";
            case 454, 895 -> "mobile rotto";
            case 471 -> "candela";
            case 482 -> "musicassetta";
            case 503, 515, 631, 775 -> "scarpe";
            case 520 -> "cassetta";
            case 527 -> "mobile rotto";
            case 530 -> "pannolino";
            case 533 -> "tavolo";
            case 546, 551, 652, 892 -> "piccolo elettrodomestico";
            case 552, 630, 839 -> "cosmetico";
            case 560, 766 -> "sedia";
            case 573 -> "bicchiere";
            case 590 -> "asciugacapelli";
            case 607 -> "ferro da stiro";
            case 832 -> "divano";
            case 883 -> "aspirapolvere elettrico";
            case 911 -> "posate di legno";
            case 419, 564 -> "penna";
            case 441, 738, 899, 908 -> "bottiglia";
            case 442 -> "bicchiere";
            case 456 -> "tappo";
            case 479 -> "cartone";
            case 488 -> "cellulare";
            case 505 -> "tazza";
            case 528, 621, 682 -> "computer";
            case 535 -> "lavastoviglie";
            case 550 -> "busta";
            case 609 -> "jeans";
            case 665, 852 -> "monitor";
            case 729 -> "busta di plastica";
            case 761 -> "frigorifero";
            case 771 -> "scarpe";
            case 805 -> "flacone";
            case 837, 838 -> "occhiali";
            case 851 -> "giocattolo";
            case 860 -> "tostapane";
            case 898 -> "lavatrice";
            case 918 -> "fumetto";
            case 922 -> "libro";
            case 937, 938, 939, 940, 941, 942, 943, 944, 945, 946, 947 -> "scarti di verdura";
            case 949, 950, 951, 952, 953, 954, 956, 957, 958 -> "scarto di frutta";
            case 955 -> "banana";
            case 931, 932, 933 -> "pane";
            case 934, 935, 936, 960, 963, 965, 966 -> "avanzi di cibo";
            case 986 -> "fiori recisi";
            case 964 -> "avanzi di pizza";
            case 969 -> "bicchiere";
            default -> null;
        };
    }
}
