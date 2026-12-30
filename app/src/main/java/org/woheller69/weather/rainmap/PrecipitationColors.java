package org.woheller69.weather.rainmap;

import java.util.HashMap;
import java.util.Map;

/**
 * Common colors of rain and snow for all sources of the map: rain is green, yellow and red, snow is blue and pink.
 * They are the same as in the HRRR images: https://mesonet.agron.iastate.edu/GIS/legends/REFP.png
 */
class PrecipitationColors {
    private static final float STEP = 2.5f;  // dBZ between two colors, the first one is 0 dBZ
    private static final int[] RAIN = {0xEEF8EA, 0xE5F5E0, 0xD6EFD0, 0xC7E9C0, 0xB4E1AD, 0xA0D99B, 0x8ACE88, 0x73C476,
            0x5AB769, 0x40AA5D, 0x319A50, 0x228A44, 0x117B38, 0x006C2C, 0x005723, 0x00441B, 0xFFE81A, 0xFFD710,
            0xFFC505, 0xFFB700, 0xFFAB00, 0xFFA000, 0xFF6A00, 0xE01020};
    private static final int[] SNOW = {0xB4DAE6, 0x99CCDD, 0x81C0D5, 0x66B3CC, 0x4EA6C4, 0x3399BB, 0x1B8DB3, 0x0080AA,
            0x0073A2, 0x006699, 0x005A91, 0x004D88, 0x003F7F, 0x003377, 0x00266E, 0x001A66, 0x8D003B, 0xB80B4E,
            0xD81B6A, 0xE53592, 0xDF66B0, 0xCD8BC2};
    // Only used by the HRRR images
    private static final int[] FREEZING_RAIN = {0xFFEEE6, 0xFEE6DA, 0xFEDECF, 0xFDD0BC, 0xFCC2AA, 0xFCB499, 0xFCA588, 0xFC9576,
            0xFC8767, 0xFB7858, 0xFB694A, 0xF7593F, 0xF24734, 0xEC382B, 0xDE2B25, 0xD11E1F, 0xC4161C, 0xB61319};
    private static final int[] SLEET = {0xF8F6FA, 0xF3F1F7, 0xEEECF4, 0xE6E5F1, 0xDEDDED, 0xD5D5E9, 0xCACAE3, 0xBEBFDD,
            0xB4B4D7, 0xA9A7CF, 0x9E9AC8, 0x9390C3, 0x8885BE, 0x7E79B8, 0x7669AF, 0x6E58A7, 0x66499F, 0x5E3A98};

    // Colors of RainViewer for -10, -9, -8... dBZ, column "Universal Blue" of
    // https://www.rainviewer.com/files/rainviewer_api_colors_table.csv
    private static final int LIVE_START = -10;
    private static final int[] LIVE_RAIN = {
            0x14636159, 0x1966635A, 0x1E69665C, 0x246C685D, 0x296F6B5F, 0x2E726E61, 0x34757062, 0x39787364, 0x3E7C7565, 0x447F7867,
            0x49827B69, 0x4E857D6A, 0x5488806C, 0x598B826D, 0x5E8E856F, 0x64928871, 0x6E9E9375, 0x78AA9E79, 0x82B6A97E, 0x8CC2B482,
            0x96CEC087, 0xA0D2C48B, 0xAAD6C88F, 0xB4DACC93, 0xBEDED097, 0xFF88DDEE, 0xFF6CD1EB, 0xFF51C5E8, 0xFF36BAE5, 0xFF1BAEE2,
            0xFF00A3E0, 0xFF009AD5, 0xFF0091CA, 0xFF0088BF, 0xFF007FB4, 0xFF0077AA, 0xFF0070A3, 0xFF00699C, 0xFF006295, 0xFF005B8E,
            0xFF005588, 0xFF005180, 0xFF004E78, 0xFF004A70, 0xFF004768, 0xFFFFEE00, 0xFFFFE000, 0xFFFFD200, 0xFFFFC500, 0xFFFFB700,
            0xFFFFAA00, 0xFFFF9F00, 0xFFFF9500, 0xFFFF8B00, 0xFFFF8100, 0xFFFF4400, 0xFFF23600, 0xFFE62800, 0xFFD91B00, 0xFFCD0D00,
            0xFFC10000, 0xFFA80000, 0xFF8F0000, 0xFF760000, 0xFF5D0000, 0xFFFFAAFF, 0xFFFF9FFF, 0xFFFF95FF, 0xFFFF8BFF, 0xFFFF81FF,
            0xFFFF77FF, 0xFFFF6CFF, 0xFFFF62FF, 0xFFFF58FF, 0xFFFF4EFF};
    private static final int[] LIVE_SNOW = {
            0x00CFFFFF, 0x0CCEFFFF, 0x19CDFFFF, 0x26CCFFFF, 0x33CBFFFF, 0x3FCBFFFF, 0x4CCAFFFF, 0x59C9FFFF, 0x66C8FFFF, 0x72C7FFFF,
            0x7FC7FFFF, 0x8CC6FFFF, 0x99C5FFFF, 0xA5C4FFFF, 0xB2C3FFFF, 0xBFC3FFFF, 0xCCC2FFFF, 0xD8C1FFFF, 0xE5C0FFFF, 0xF2BFFFFF,
            0xFFBFFFFF, 0xFFB8F8FF, 0xFFB2F2FF, 0xFFABEBFF, 0xFFA5E5FF, 0xFF9FDFFF, 0xFF98D8FF, 0xFF92D2FF, 0xFF8BCBFF, 0xFF85C5FF,
            0xFF7FBFFF, 0xFF78B8FF, 0xFF72B2FF, 0xFF6BABFF, 0xFF65A5FF, 0xFF5F9FFF, 0xFF5B9BFF, 0xFF5898FF, 0xFF5595FF, 0xFF5292FF,
            0xFF4F8FFF, 0xFF4B8BFF, 0xFF4888FF, 0xFF4585FF, 0xFF4282FF, 0xFF3F7FFF, 0xFF3B7BFF, 0xFF3878FF, 0xFF3575FF, 0xFF3272FF,
            0xFF2F6FFF, 0xFF2B6BFF, 0xFF2868FF, 0xFF2565FF, 0xFF2262FF, 0xFF1F5FFF, 0xFF1B5BFF, 0xFF1858FF, 0xFF1555FF, 0xFF1252FF,
            0xFF0F4FFF, 0xFF0C4BFF, 0xFF0948FF, 0xFF0645FF, 0xFF0242FF, 0xFF003FFF, 0xFF003BFF, 0xFF0038FF, 0xFF0035FF, 0xFF0032FF,
            0xFF002FFF, 0xFF002BFF, 0xFF0028FF, 0xFF0025FF, 0xFF0022FF};

    /** Color without alpha */
    static int get(float dbz, boolean snow) {
        int[] colors = snow ? SNOW : RAIN;
        return colors[Math.max(0, Math.min(colors.length - 1, Math.round(dbz / STEP)))];
    }

    /** Radar reflectivity for a precipitation rate in mm/h of water (Marshall-Palmer) */
    static float toDbz(float rate) {
        return (float) (10 * Math.log10(200 * Math.pow(rate, 1.6)));
    }

    /** Strength of HRRR colors: 0 = dry, 1 = 0 dBZ, 2 = 2.5 dBZ... */
    static class Strengths {
        private final Map<Integer, Integer> known = new HashMap<>();
        private int lastColor = 0;
        private int lastStrength = 0;

        int get(int color) {
            if (color == lastColor) return lastStrength;
            Integer strength = known.get(color);
            if (strength == null) {
                strength = color >>> 24 < 128 ? 0 : find(color) + 1;
                known.put(color, strength);
            }
            lastColor = color;
            lastStrength = strength;
            return strength;
        }

        private static int find(int color) {
            int best = 0, bestDistance = Integer.MAX_VALUE;
            for (int[] colors : new int[][]{RAIN, SNOW, FREEZING_RAIN, SLEET}) {
                for (int i = 0; i < colors.length; i++) {
                    int distance = getDistance(color, colors[i]);
                    if (distance >= bestDistance) continue;
                    bestDistance = distance;
                    best = i;
                }
            }
            return best;
        }
    }

    /** Replaces the colors of a RainViewer image (not premultiplied) */
    static void convertLive(int[] pixels) {
        Map<Integer, Integer> known = new HashMap<>();
        int lastFrom = 0, lastTo = 0;
        for (int i = 0; i < pixels.length; i++) {
            int color = pixels[i];
            if (color != lastFrom) {
                lastFrom = color;
                Integer to = known.get(color);
                if (to == null) known.put(color, to = convertLive(color));
                lastTo = to;
            }
            pixels[i] = lastTo;
        }
    }

    private static int convertLive(int color) {
        if (color >>> 24 == 0) return 0;
        int best = 0, bestDistance = Integer.MAX_VALUE;
        boolean snow = false;
        for (int table = 0; table < 2; table++) {
            int[] colors = table == 0 ? LIVE_RAIN : LIVE_SNOW;
            for (int i = 0; i < colors.length; i++) {
                int alpha = (color >>> 24) - (colors[i] >>> 24);
                int distance = getDistance(color, colors[i]) + alpha * alpha;
                if (distance >= bestDistance) continue;
                bestDistance = distance;
                best = i;
                snow = table == 1;
            }
        }
        return color & 0xFF000000 | get(best + LIVE_START, snow);
    }

    private static int getDistance(int a, int b) {
        int red = (a >> 16 & 255) - (b >> 16 & 255);
        int green = (a >> 8 & 255) - (b >> 8 & 255);
        int blue = (a & 255) - (b & 255);
        return red * red + green * green + blue * blue;
    }
}
