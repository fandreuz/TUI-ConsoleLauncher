package ohi.andre.consolelauncher.managers;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.IBinder;
import android.text.Editable;
import android.text.InputType;
import android.text.Layout;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.ScrollView;
import android.widget.TextView;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

import ohi.andre.consolelauncher.commands.main.MainPack;
import ohi.andre.consolelauncher.managers.xml.XMLPrefsManager;
import ohi.andre.consolelauncher.managers.xml.options.Behavior;
import ohi.andre.consolelauncher.managers.xml.options.Theme;
import ohi.andre.consolelauncher.managers.xml.options.Ui;
import ohi.andre.consolelauncher.tuils.LongClickMovementMethod;
import ohi.andre.consolelauncher.commands.CommandAbstraction;
import ohi.andre.consolelauncher.tuils.LongClickableSpan;
import ohi.andre.consolelauncher.tuils.OutlineEditText;
import ohi.andre.consolelauncher.tuils.PrivateIOReceiver;
import ohi.andre.consolelauncher.tuils.Tuils;
import ohi.andre.consolelauncher.tuils.interfaces.CommandExecuter;

/*Copyright Francesco Andreuzzi

Licensed under the Apache License, Version 2.0 (the "License");
you may not use this file except in compliance with the License.
You may obtain a copy of the License at

    http://www.apache.org/licenses/LICENSE-2.0

Unless required by applicable law or agreed to in writing, software
distributed under the License is distributed on an "AS IS" BASIS,
WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
See the License for the specific language governing permissions and
limitations under the License.*/

public class TerminalManager {

    private final int SCROLL_DELAY = 200;
    private final int CMD_LIST_SIZE = 200;

    public static final int CATEGORY_INPUT = 10, CATEGORY_OUTPUT = 11, CATEGORY_NO_COLOR = 20;

    public static int NO_COLOR = Integer.MAX_VALUE;

    private long lastEnter;

    private String prefix;
    private String suPrefix;

    private ScrollView mScrollView;
    private TextView mTerminalView;
    private EditText mInputView;

    private TextView mPrefix;
    private boolean suMode;

    private List<String> cmdList = new ArrayList<>(CMD_LIST_SIZE);
    private int howBack = -1;
    private String histPrefix = "";
    private String currentGhost = "";
    private static final String HISTORY_PREFS = "tui_history";
    private static final String HISTORY_KEY = "cmds";

    private Runnable mScrollRunnable = new Runnable() {
        @Override
        public void run() {
            mScrollView.fullScroll(ScrollView.FOCUS_DOWN);
            mInputView.requestFocus();
        }
    };

    private MainPack mainPack;

    private boolean defaultHint = true;

    private int clearCmdsCount= 0;

    private int clearAfterCmds, clearAfterMs, maxLines;
    private Runnable clearRunnable = new Runnable() {

        @Override
        public void run() {
            clear();
            mTerminalView.postDelayed(this, clearAfterMs);
        }
    };

    private String inputFormat, outputFormat;
    private int inputColor, outputColor;

    private boolean clickCommands, longClickCommands;

    public Context mContext;

    private CommandExecuter executer;

    public TerminalManager(final TextView terminalView, EditText inputView, TextView prefixView, ImageView submitView, final ImageView backView, ImageButton nextView, ImageButton deleteView,
                           ImageButton pasteView, final Context context, MainPack mainPack, CommandExecuter executer) {
        if (terminalView == null || inputView == null || prefixView == null)
            throw new UnsupportedOperationException();

        this.mContext = context;
        this.executer = executer;

        this.mainPack = mainPack;

        this.clickCommands = XMLPrefsManager.getBoolean(Behavior.click_commands);
        this.longClickCommands = XMLPrefsManager.getBoolean(Behavior.long_click_commands);

        this.clearAfterMs = XMLPrefsManager.getInt(Behavior.clear_after_seconds) * 1000;
        this.clearAfterCmds = XMLPrefsManager.getInt(Behavior.clear_after_cmds);
        this.maxLines = XMLPrefsManager.getInt(Behavior.max_lines);

        inputFormat = XMLPrefsManager.get(Behavior.input_format);
        outputFormat = XMLPrefsManager.get(Behavior.output_format);

        inputColor = XMLPrefsManager.getColor(Theme.input_color);
        outputColor = XMLPrefsManager.getColor(Theme.output_color);

        prefix = XMLPrefsManager.get(Ui.input_prefix);
        suPrefix = XMLPrefsManager.get(Ui.input_root_prefix);

        int ioSize = XMLPrefsManager.getInt(Ui.input_output_size);

        prefixView.setTypeface(Tuils.getTypeface(context));
        prefixView.setTextColor(XMLPrefsManager.getColor(Theme.input_color));
        prefixView.setTextSize(ioSize);
        prefixView.setText(fishPrompt(prefix));
        this.mPrefix = prefixView;

        int toolbarColor = XMLPrefsManager.getColor(Theme.toolbar_color);
        int enterColor = XMLPrefsManager.getColor(Theme.enter_color);

        if (submitView != null) {
            submitView.setColorFilter(enterColor, android.graphics.PorterDuff.Mode.SRC_IN);
            submitView.setOnClickListener(v -> onNewInput());
        }

        if (backView != null) {
            backView.setColorFilter(toolbarColor, android.graphics.PorterDuff.Mode.SRC_IN);
            backView.setBackgroundColor(0);
            backView.setOnClickListener(v -> onBackPressed());
        }

        if (nextView != null) {
            nextView.setColorFilter(toolbarColor, android.graphics.PorterDuff.Mode.SRC_IN);
            nextView.setBackgroundColor(0);
            nextView.setOnClickListener(v -> onNextPressed());
        }

        if (pasteView != null) {
            pasteView.setColorFilter(toolbarColor, android.graphics.PorterDuff.Mode.SRC_IN);
            pasteView.setBackgroundColor(0);
            pasteView.setOnClickListener(v -> {
                String text = Tuils.getTextFromClipboard(context);
                if(text != null && text.length() > 0) {
                    setInput(getInput() + text);
                }
            });
        }

        if (deleteView != null) {
            deleteView.setColorFilter(toolbarColor, android.graphics.PorterDuff.Mode.SRC_IN);
            deleteView.setBackgroundColor(0);
            deleteView.setOnClickListener(v -> setInput(Tuils.EMPTYSTRING));
        }

        this.mTerminalView = terminalView;
        this.mTerminalView.setTypeface(Tuils.getTypeface(context));
        this.mTerminalView.setTextSize(ioSize);
        this.mTerminalView.setFocusable(false);
        this.mTerminalView.setMovementMethod(LongClickMovementMethod.getInstance(XMLPrefsManager.getInt(Behavior.long_click_duration)));

        int hintColor = XMLPrefsManager.getColor(Theme.session_info_color);

        ColorStateList list = mTerminalView.getHintTextColors();
        try {
            Field colors = list.getClass().getDeclaredField("mColors");
            Field dColor = list.getClass().getDeclaredField("mDefaultColor");

            colors.setAccessible(true);
            dColor.setAccessible(true);

            int[] a = (int[]) colors.get(list);
            for(int c = 0; c < a.length; c++) {
                a[c] = hintColor;
            }

            colors.set(list, a);
            dColor.set(list, hintColor);
        } catch (Exception e) {
            Tuils.log(e);
        }

        if(clearAfterMs > 0) this.mTerminalView.postDelayed(clearRunnable, clearAfterMs);
        if(maxLines > 0) {
            this.mTerminalView.getViewTreeObserver().addOnPreDrawListener(() -> {
                if(TerminalManager.this.mTerminalView == null) return true;

                Layout l = terminalView.getLayout();
                if(l == null) return true;

                int count = l.getLineCount() - 1;

                if(count > maxLines) {
                    int excessive = count - maxLines;

                    CharSequence text = terminalView.getText();
                    while (excessive >= 0) {
                        int index = TextUtils.indexOf(text, Tuils.NEWLINE);
                        if(index == -1) break;
                        text = text.subSequence(index + 1, text.length());
                        excessive--;
                    }

                    terminalView.setText(text);
                }

                return true;
            });
        }

        View v = mTerminalView;
        do {
            v = (View) v.getParent();
        } while (!(v instanceof ScrollView));
        this.mScrollView = (ScrollView) v;

        this.mInputView = inputView;
        this.mInputView.setTextSize(ioSize);
        this.mInputView.setTextColor(XMLPrefsManager.getColor(Theme.input_color));
        this.mInputView.setTypeface(Tuils.getTypeface(context));
        this.mInputView.setHint(Tuils.getHint(mainPack.currentDirectory.getAbsolutePath()));
        this.mInputView.setInputType(InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        Tuils.setCursorDrawableColor(this.mInputView, XMLPrefsManager.getColor(Theme.cursor_color));
        this.mInputView.setHighlightColor(Color.TRANSPARENT);

        loadHistory(context);
        final int ghostColor = XMLPrefsManager.getColor(Theme.hint_color);
        this.mInputView.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence cs, int st, int c, int af) {}

            @Override
            public void onTextChanged(CharSequence cs, int st, int b, int c) {}

            @Override
            public void afterTextChanged(Editable e) {
                currentGhost = computeGhost(e.toString());
                if(mInputView instanceof OutlineEditText) ((OutlineEditText) mInputView).setGhost(currentGhost, ghostColor);
            }
        });
        this.mInputView.setOnEditorActionListener((v1, actionId, event) -> {
            if(!mInputView.hasFocus()) mInputView.requestFocus();

//                physical enter
            if(actionId == KeyEvent.ACTION_DOWN) {
                if(lastEnter == 0) {
                    lastEnter = System.currentTimeMillis();
                } else {
                    long difference = System.currentTimeMillis() - lastEnter;
                    lastEnter = System.currentTimeMillis();
                    if(difference < 350) {
                        return true;
                    }
                }
            }

            if (actionId == EditorInfo.IME_ACTION_GO || actionId == EditorInfo.IME_ACTION_DONE || actionId == KeyEvent.ACTION_DOWN) {
                onNewInput();
            }

//                if (event == null && actionId == EditorInfo.IME_NULL) onNewInput();
//                if (event != null && event.getAction() == KeyEvent.ACTION_DOWN && event.getKeyCode() == KeyEvent.KEYCODE_ENTER) onNewInput();

            return true;
        });
//        if(autoLowerFirstChar) {
//            this.mInputView.setFilters(new InputFilter[] {new InputFilter() {
//                @Override
//                public CharSequence filter(CharSequence source, int start, int end, Spanned dest, int dstart, int dend) {
//                    if (dstart == 0 && dend == 0 && start == 0 && end == 1 && source.length() > 0) {
//                        return TextUtils.concat(source.toString().toLowerCase().charAt(0) + Tuils.EMPTYSTRING, source.subSequence(1,source.length()));
//                    }
//
//                    return source;
//                }
//            }});
//        }
    }

    private void setupNewInput() {
        mInputView.setText(Tuils.EMPTYSTRING);

        if(defaultHint) {
            mInputView.setHint(Tuils.getHint(mainPack.currentDirectory.getAbsolutePath()));
        }

        requestInputFocus();
    }

    private boolean onNewInput() {
        if (mInputView == null) {
            return false;
        }

        CharSequence input = mInputView.getText();

        String cmd = input.toString().trim();

        Object obj = null;
        try {
            obj = ((Spannable) input).getSpans(0, input.length(), AppsManager.LaunchInfo.class)[0];
        } catch (Exception e) {
//            an error will probably be thrown everytime, but we don't need to track it
        }

        if(input.length() > 0) {
            clearCmdsCount++;
            if(clearCmdsCount != 0 && clearAfterCmds > 0 && clearCmdsCount % clearAfterCmds == 0) clear();

            writeToView(input, CATEGORY_INPUT);

            cmdList.remove(cmd);
            if(cmdList.size() >= CMD_LIST_SIZE) {
                cmdList.remove(0);
            }
            cmdList.add(cmd);
            howBack = -1;
            saveHistory();
        }

//        DO NOT USE THE INTENT APPROACH
//        apps are not launching properly, when one has been launched, an other attempt will show always the same
//
//        Intent intent = new Intent(MainManager.ACTION_EXEC);
//        intent.putExtra(MainManager.CMD, cmd);
//        intent.putExtra(MainManager.CMD_COUNT, MainManager.commandCount);
//
//        Parcelable p = null;
//        if(obj instanceof Parcelable) p = (Parcelable) obj;
//        intent.putExtra(MainManager.PARCELABLE, p);
//
//        LocalBroadcastManager.getInstance(mContext.getApplicationContext()).sendBroadcast(intent);

        executer.execute(obj == null ? fuzzyLaunch(cmd) : cmd, obj);

//        because it will clear suggestions without refilling them, because "aftertextchanged" wont be called
//        if(cmd.length() > 0) LocalBroadcastManager.getInstance(mContext.getApplicationContext()).sendBroadcast(new Intent(UIManager.ACTION_CLEAR_SUGGESTIONS));

        setupNewInput();

        return true;
    }

    public void setOutput(CharSequence output, int type) {
        if (output == null || output.length() == 0) return;

        writeToView(output, type);
    }

    public void setOutput(int color, CharSequence output) {
        if(output == null || output.length() == 0) return;

        if(color == TerminalManager.NO_COLOR) {
            color = XMLPrefsManager.getColor(Theme.output_color);
        }

        SpannableString si = new SpannableString(output);
        si.setSpan(new ForegroundColorSpan(color), 0, output.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);

        CharSequence s = TextUtils.concat(Tuils.NEWLINE, si);
        writeToView(s);
    }

    public String getTerminalText() {
        return mTerminalView.getText().toString();
    }

    private boolean isBrowsing() {
        return howBack >= 0 && howBack < cmdList.size() && cmdList.get(howBack).equals(getInput());
    }

    // prefix search: whatever you typed before pressing back filters the history
    public void onBackPressed() {
        if(cmdList.size() == 0) return;

        boolean browsing = isBrowsing();
        int from;
        if(browsing) {
            from = howBack - 1;
        } else {
            histPrefix = getInput();
            from = cmdList.size() - 1;
        }

        while(from >= 0 && (!cmdList.get(from).startsWith(histPrefix) || (!browsing && cmdList.get(from).equals(histPrefix)))) from--;
        if(from < 0) return;

        howBack = from;
        setInput(cmdList.get(howBack));
    }

    // when not browsing history, "next" accepts the ghost suggestion (like the right arrow in fish)
    public void onNextPressed() {
        if(!isBrowsing()) {
            if(currentGhost.length() > 0 && getInput().length() > 0) {
                setInput(getInput() + currentGhost);
            }
            return;
        }

        int next = howBack + 1;
        while(next < cmdList.size() && !cmdList.get(next).startsWith(histPrefix)) next++;

        howBack = next;
        setInput(next >= cmdList.size() ? histPrefix : cmdList.get(next));
    }

    private void loadHistory(Context c) {
        try {
            String saved = c.getSharedPreferences(HISTORY_PREFS, Context.MODE_PRIVATE).getString(HISTORY_KEY, "");
            if(saved == null || saved.length() == 0) return;

            for(String line : saved.split("\n")) {
                if(line.length() > 0) cmdList.add(line);
            }
            while(cmdList.size() > CMD_LIST_SIZE) cmdList.remove(0);
        } catch (Exception e) {
            Tuils.log(e);
        }
    }

    private void saveHistory() {
        try {
            StringBuilder sb = new StringBuilder();
            for(String line : cmdList) sb.append(line).append('\n');
            mContext.getSharedPreferences(HISTORY_PREFS, Context.MODE_PRIVATE).edit().putString(HISTORY_KEY, sb.toString()).apply();
        } catch (Exception e) {
            Tuils.log(e);
        }
    }

    // ghost suggestion: most recent matching history entry, then most-launched app, then command name
    private String computeGhost(String in) {
        if(in.length() == 0) return "";

        for(int i = cmdList.size() - 1; i >= 0; i--) {
            String h = cmdList.get(i);
            if(h.length() > in.length() && h.startsWith(in)) return h.substring(in.length());
        }

        if(in.indexOf(' ') != -1) return "";

        String app = appGhost(in);
        if(app.length() > 0) return app;

        try {
            String low = in.toLowerCase();
            CommandAbstraction[] cmds = mainPack.commandGroup.getCommands();
            if(cmds != null) {
                for(CommandAbstraction c : cmds) {
                    String name = c.getClass().getSimpleName();
                    if(name.length() > low.length() && name.toLowerCase().startsWith(low)) return name.substring(low.length());
                }
            }
        } catch (Exception e) {
            return "";
        }
        return "";
    }

    private String appGhost(String in) {
        if(mainPack == null || mainPack.appsManager == null || in.length() == 0 || in.indexOf(' ') != -1) return "";

        try {
            String low = in.toLowerCase();
            AppsManager.LaunchInfo best = null;
            for(AppsManager.LaunchInfo i : mainPack.appsManager.shownApps()) {
                if(i == null || i.unspacedLowercaseLabel == null) continue;
                if(i.unspacedLowercaseLabel.length() > low.length() && i.unspacedLowercaseLabel.startsWith(low)) {
                    if(best == null || i.launchedTimes > best.launchedTimes) best = i;
                }
            }
            return best == null ? "" : best.unspacedLowercaseLabel.substring(low.length());
        } catch (Exception e) {
            return "";
        }
    }

    // Enter on a partial app name launches the app shown as ghost text.
    // Real commands, aliases and exact app names are never touched.
    private String fuzzyLaunch(String cmd) {
        if(cmd.length() < 2 || cmd.indexOf(' ') != -1) return cmd;

        String rest = appGhost(cmd);
        if(rest.length() == 0) return cmd;

        try {
            CommandAbstraction[] cmds = mainPack.commandGroup.getCommands();
            if(cmds != null) {
                for(CommandAbstraction c : cmds) {
                    if(c.getClass().getSimpleName().equals(cmd)) return cmd;
                }
            }

            String[] alias = mainPack.aliasManager.getAlias(cmd, false);
            if(alias != null && alias.length > 0 && alias[0] != null) return cmd;

            if(mainPack.appsManager.findLaunchInfoWithLabel(cmd, AppsManager.SHOWN_APPS) != null) return cmd;
        } catch (Exception e) {
            return cmd;
        }

        return cmd.toLowerCase() + rest;
    }

    public static final String FORMAT_INPUT = "%i";
    public static final String FORMAT_OUTPUT = "%o";
    public static final String FORMAT_PREFIX = "%p";
    public static final String FORMAT_NEWLINE = "%n";

    private void writeToView(CharSequence text, int type) {
        text = getFinalText(text, type);
        text = TextUtils.concat(Tuils.NEWLINE, text);
        writeToView(text);
    }

    private void writeToView(final CharSequence text) {
        mTerminalView.post(() -> {
            mTerminalView.append(text);
            scrollToEnd();
        });
    }

    private CharSequence getFinalText(CharSequence t, int type) {
        CharSequence s;
        switch (type) {
            case CATEGORY_INPUT:
                t = t.toString();

                boolean su = t.toString().startsWith("su ") || suMode;

                SpannableString si = Tuils.span(inputFormat, inputColor);
                if(clickCommands || longClickCommands) si.setSpan(new LongClickableSpan(clickCommands ? t.toString() : null, longClickCommands ? t.toString() : null, PrivateIOReceiver.ACTION_INPUT), 0,
                        si.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);

                s = TimeManager.instance.replace(si);
                s = TextUtils.replace(s,
                        new String[] {FORMAT_INPUT, FORMAT_PREFIX, FORMAT_NEWLINE, FORMAT_INPUT.toUpperCase(), FORMAT_PREFIX.toUpperCase(), FORMAT_NEWLINE.toUpperCase()},
                        new CharSequence[] {t, su ? suPrefix : prefix, Tuils.NEWLINE, t, su ? suPrefix : prefix, Tuils.NEWLINE});

                break;
            case CATEGORY_OUTPUT:
                t = t.toString();

                SpannableString so = Tuils.span(outputFormat, outputColor);

                s = TextUtils.replace(so,
                        new String[] {FORMAT_OUTPUT, FORMAT_NEWLINE, FORMAT_OUTPUT.toUpperCase(), FORMAT_NEWLINE.toUpperCase()},
                        new CharSequence[] {t, Tuils.NEWLINE, t, Tuils.NEWLINE});

                break;
//            already colored here
            case CATEGORY_NO_COLOR:
                s = t;
                break;
            default:
                return null;
        }

        return s;
    }

    public void simulateEnter() {
        onNewInput();
    }

    public String getInput() {
        return mInputView.getText().toString();
    }

    public void setInput(String input, Object obj) {
        SpannableString spannable = new SpannableString(input);
        if(obj != null) {
            spannable.setSpan(obj, 0, input.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }

        mInputView.setText(spannable);
        focusInputEnd();
    }

    public void setInput(String input) {
        setInput(input, null);
    }

    public void setHint(String hint) {
        defaultHint = false;

        if(mInputView != null) {
            mInputView.setHint(hint);
        }
    }

    public void setDefaultHint() {
        defaultHint = true;

        if(mInputView != null) {
            mInputView.setHint(Tuils.getHint(mainPack.currentDirectory.getAbsolutePath()));
        }
    }

    public void focusInputEnd() {
        mInputView.setSelection(getInput().length());
    }

    public void scrollToEnd() {
        mScrollView.postDelayed(mScrollRunnable, SCROLL_DELAY);
    }

    public void requestInputFocus() {
        mInputView.requestFocus();
    }

    public IBinder getInputWindowToken() {
        return mInputView.getWindowToken();
    }

    public View getInputView() {
        return mInputView;
    }

    public void clear() {
        mTerminalView.post(() -> mTerminalView.setText(Tuils.EMPTYSTRING));
        cmdList.clear();
        clearCmdsCount = 0;
    }

    // fish-style prompt: path part in prompt_color, trailing arrow/symbol in enter_color
    private static CharSequence fishPrompt(String p) {
        String s = p.endsWith(Tuils.SPACE) ? p : p + Tuils.SPACE;
        SpannableString ss = new SpannableString(s);
        int end = s.trim().length();
        if (end == 0) return ss;

        char last = s.charAt(end - 1);
        int arrow = (last == '\u276f' || last == '$' || last == '#' || last == '>') ? end - 1 : -1;
        int pathEnd = arrow == -1 ? end : arrow;

        if (pathEnd > 0) {
            ss.setSpan(new ForegroundColorSpan(XMLPrefsManager.getColor(Theme.prompt_color)), 0, pathEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        if (arrow != -1) {
            ss.setSpan(new ForegroundColorSpan(XMLPrefsManager.getColor(Theme.enter_color)), arrow, arrow + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return ss;
    }

    public void onRoot() {
        ((Activity) mContext).runOnUiThread(() -> {
            suMode = true;
            mPrefix.setText(fishPrompt(suPrefix));
        });
    }

    public void onStandard() {
        ((Activity) mContext).runOnUiThread(() -> {
            suMode = false;
            mPrefix.setText(fishPrompt(prefix));
        });
    }
}
