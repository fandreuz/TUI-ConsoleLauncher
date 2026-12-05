package ohi.andre.consolelauncher.managers;

import android.text.Editable;
import android.text.Spanned;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;

import ohi.andre.consolelauncher.commands.CommandAbstraction;
import ohi.andre.consolelauncher.commands.main.MainPack;

/**
 * fish-style syntax highlighting for the input field:
 * known command/alias/app = blue, unknown command (once finished) = red,
 * -options = cyan, "quoted text" = yellow.
 */
public class FishInputHighlighter implements TextWatcher {

    private static final int VALID = 0xFF61AFEF;
    private static final int INVALID = 0xFFE06C75;
    private static final int OPTION = 0xFF56B6C2;
    private static final int QUOTE = 0xFFE5C07B;

    private static class HighlightSpan extends ForegroundColorSpan {
        HighlightSpan(int color) {
            super(color);
        }
    }

    private final MainPack pack;

    public FishInputHighlighter(MainPack pack) {
        this.pack = pack;
    }

    @Override
    public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

    @Override
    public void onTextChanged(CharSequence s, int start, int before, int count) {}

    @Override
    public void afterTextChanged(Editable s) {
        HighlightSpan[] old = s.getSpans(0, s.length(), HighlightSpan.class);
        for (HighlightSpan o : old) s.removeSpan(o);

        int len = s.length();
        int i = 0;
        boolean first = true;

        while (i < len) {
            char c = s.charAt(i);
            if (Character.isWhitespace(c)) {
                i++;
                continue;
            }

            int start = i;
            if (c == '"' || c == '\'') {
                i++;
                while (i < len && s.charAt(i) != c) i++;
                if (i < len) i++;
                paint(s, start, i, QUOTE);
            } else {
                while (i < len && !Character.isWhitespace(s.charAt(i))) i++;
                String word = s.subSequence(start, i).toString();

                if (first) {
                    boolean finished = i < len;
                    if (isKnown(word, s.toString().trim())) paint(s, start, i, VALID);
                    else if (finished) paint(s, start, i, INVALID);
                } else if (word.startsWith("-") && word.length() > 1) {
                    paint(s, start, i, OPTION);
                }
            }
            first = false;
        }
    }

    private void paint(Editable s, int start, int end, int color) {
        if (end > start) s.setSpan(new HighlightSpan(color), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }

    private boolean isKnown(String word, String whole) {
        if (pack == null) return true;
        try {
            if (pack.commandGroup != null) {
                CommandAbstraction[] cmds = pack.commandGroup.getCommands();
                if (cmds != null) {
                    for (CommandAbstraction c : cmds) {
                        if (c.getClass().getSimpleName().equals(word)) return true;
                    }
                }
            }
            if (pack.aliasManager != null) {
                String[] a = pack.aliasManager.getAlias(word, false);
                if (a != null && a.length > 0 && a[0] != null) return true;
            }
            if (pack.appsManager != null) {
                if (pack.appsManager.findLaunchInfoWithLabel(word, AppsManager.SHOWN_APPS) != null) return true;
                if (pack.appsManager.findLaunchInfoWithLabel(whole, AppsManager.SHOWN_APPS) != null) return true;
            }
        } catch (Exception e) {
            return true;
        }
        return false;
    }
}
