package work.doubao.gesture.runtime;

/** English variants of configured punctuation; the stored configuration stays intact. */
final class SwipeSymbols {
    private SwipeSymbols() {}

    static String forEnglish(String text) {
        StringBuilder converted = null;
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            String replacement = null;
            // Full-width ASCII punctuation only; preserve full-width letters/numbers.
            if ((ch >= '\uff01' && ch <= '\uff0f')
                    || (ch >= '\uff1a' && ch <= '\uff20')
                    || (ch >= '\uff3b' && ch <= '\uff40')
                    || (ch >= '\uff5b' && ch <= '\uff5e')) {
                replacement = String.valueOf((char) (ch - 0xfee0));
            } else {
                switch (ch) {
                    case '。': replacement = "."; break;
                    case '、': replacement = ","; break;
                    case '“': case '”': case '「': case '」':
                    case '『': case '』': replacement = "\""; break;
                    case '‘': case '’': replacement = "'"; break;
                    case '【': case '〔': replacement = "["; break;
                    case '】': case '〕': replacement = "]"; break;
                    case '《': case '〈': replacement = "<"; break;
                    case '》': case '〉': replacement = ">"; break;
                    case '—': replacement = "-"; break;
                    case '…': replacement = "..."; break;
                    default: break;
                }
            }
            if (replacement != null) {
                if (converted == null) {
                    converted = new StringBuilder(text.length());
                    converted.append(text, 0, i);
                }
                converted.append(replacement);
            } else if (converted != null) {
                converted.append(ch);
            }
        }
        return converted == null ? text : converted.toString();
    }
}
