package com.example.rokidgeminisecretary;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Color;
import android.media.AudioFormat;
import android.net.Uri;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.provider.CalendarContract;
import android.provider.Settings;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.text.format.DateFormat;
import android.util.Base64;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.Inet4Address;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URL;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class MainActivity extends Activity {
    private static final int PORT = 8765;
    private static final int MAX_LOGS = 30;
    private static final String PREFS = "phone_secretary";
    private static final String KEY_CUSTOM = "custom_instructions";
    private static final String KEY_PENDING_COMMAND = "pending_command";
    private static final List<String> LOGS = new ArrayList<String>();
    private static MainActivity activeActivity;
    private static String pendingCommand = "";
    private static String pendingCustomInstructions = "";
    private static String pendingControl = "";
    private TextView status;
    private TextView details;
    private TextView logView;
    private TextView customInfo;
    private EditText commandInput;
    private EditText customInput;
    private LinearLayout customPanel;
    private LinearLayout toolsPanel;
    private Button toggleCustomButton;
    private Button toolsButton;
    private volatile boolean running;
    private ServerSocket serverSocket;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        activeActivity = this;
        buildUi();
        ensureCalendarPermission();
    }

    @Override
    protected void onDestroy() {
        running = false;
        try {
            if (serverSocket != null) serverSocket.close();
        } catch (Exception ignored) {
        }
        if (activeActivity == this) {
            activeActivity = null;
        }
        super.onDestroy();
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(24, 20, 24, 20);
        root.setGravity(Gravity.CENTER_HORIZONTAL);

        TextView title = new TextView(this);
        title.setText("Rokid Secretary Phone");
        title.setTextSize(20);
        title.setTextColor(Color.BLACK);
        root.addView(title);

        status = new TextView(this);
        status.setTextSize(15);
        status.setTextColor(Color.rgb(30, 120, 30));
        status.setPadding(0, 14, 0, 6);
        root.addView(status);

        details = new TextView(this);
        details.setTextSize(11);
        details.setTextColor(Color.DKGRAY);
        details.setMaxLines(2);
        root.addView(details);

        Button notificationAccess = new Button(this);
        notificationAccess.setText("MAIL");
        notificationAccess.setTextSize(12);
        notificationAccess.setMinHeight(0);
        notificationAccess.setPadding(4, 0, 4, 0);
        notificationAccess.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
            }
        });

        commandInput = new EditText(this);
        commandInput.setSingleLine(false);
        commandInput.setMinLines(2);
        commandInput.setHint("スマホからグラスへ質問");
        commandInput.setTextSize(14);
        root.addView(commandInput);

        LinearLayout actionRow = new LinearLayout(this);
        actionRow.setOrientation(LinearLayout.HORIZONTAL);

        Button sendCommand = new Button(this);
        sendCommand.setText("送信");
        sendCommand.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                String text = commandInput.getText().toString().trim();
                if (text.length() == 0) {
                    return;
                }
                synchronized (MainActivity.class) {
                    pendingCommand = text;
                }
                getPreferences().edit().putString(KEY_PENDING_COMMAND, text).apply();
                addAiLog("ユーザー: " + shortText(text, 160));
                updateStatus("送信待ち", "グラスが受け取るまで保持します: " + shortText(text, 80));
                commandInput.setText("");
            }
        });
        actionRow.addView(sendCommand, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        toggleCustomButton = new Button(this);
        toggleCustomButton.setText("指示");
        toggleCustomButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                boolean show = customPanel.getVisibility() != View.VISIBLE;
                customPanel.setVisibility(show ? View.VISIBLE : View.GONE);
                refreshCustomInfo();
                toggleCustomButton.setText(show ? "閉じる" : "指示");
            }
        });
        actionRow.addView(toggleCustomButton, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        customPanel = new LinearLayout(this);
        customPanel.setOrientation(LinearLayout.VERTICAL);
        customPanel.setVisibility(View.GONE);

        customInfo = new TextView(this);
        customInfo.setTextSize(12);
        customInfo.setTextColor(Color.DKGRAY);
        customInfo.setPadding(0, 6, 0, 4);
        customPanel.addView(customInfo);

        customInput = new EditText(this);
        customInput.setSingleLine(false);
        customInput.setMinLines(2);
        customInput.setMaxLines(5);
        customInput.setHint("Geminiへのカスタム指示");
        customInput.setText(getPreferences().getString(KEY_CUSTOM, ""));
        customInput.setTextSize(14);
        customPanel.addView(customInput);

        Button sendCustom = new Button(this);
        sendCustom.setText("カスタム指示をグラスへ保存");
        sendCustom.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                String text = customInput.getText().toString().trim();
                getPreferences().edit().putString(KEY_CUSTOM, text).apply();
                synchronized (MainActivity.class) {
                    pendingCustomInstructions = text;
                }
                refreshCustomInfo();
                addAiLog("カスタム指示を更新: " + shortText(text, 160));
                updateStatus("指示を保存", "次にグラスが同期したら反映します。");
            }
        });
        customPanel.addView(sendCustom);
        root.addView(customPanel);

        Button clearLogs = new Button(this);
        clearLogs.setText("削除");
        clearLogs.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                synchronized (LOGS) {
                    LOGS.clear();
                }
                refreshLogs();
            }
        });
        actionRow.addView(clearLogs, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        clearLogs.setVisibility(View.GONE);

        Button stopButton = new Button(this);
        stopButton.setText("停止");
        stopButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                synchronized (MainActivity.class) {
                    pendingControl = "stop";
                    pendingCommand = "";
                }
                getPreferences().edit().remove(KEY_PENDING_COMMAND).apply();
                addAiLog("操作: 停止 / 次の会話へ");
            }
        });
        actionRow.addView(stopButton, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        toolsButton = new Button(this);
        toolsButton.setText("操作");
        toolsButton.setTextSize(12);
        toolsButton.setMinHeight(0);
        toolsButton.setPadding(4, 0, 4, 0);
        toolsButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                boolean show = toolsPanel != null && toolsPanel.getVisibility() != View.VISIBLE;
                if (toolsPanel != null) {
                    toolsPanel.setVisibility(show ? View.VISIBLE : View.GONE);
                }
                if (customPanel != null && !show) {
                    customPanel.setVisibility(View.GONE);
                }
                toolsButton.setText(show ? "閉じる" : "操作");
            }
        });
        actionRow.addView(toolsButton, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(actionRow);

        toolsPanel = new LinearLayout(this);
        toolsPanel.setOrientation(LinearLayout.VERTICAL);
        toolsPanel.setVisibility(View.GONE);

        LinearLayout miscRow = new LinearLayout(this);
        miscRow.setOrientation(LinearLayout.HORIZONTAL);

        Button customTool = new Button(this);
        customTool.setText("指示");
        customTool.setTextSize(12);
        customTool.setMinHeight(0);
        customTool.setPadding(4, 0, 4, 0);
        customTool.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                boolean show = customPanel.getVisibility() != View.VISIBLE;
                customPanel.setVisibility(show ? View.VISIBLE : View.GONE);
            }
        });
        miscRow.addView(customTool, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        customTool.setVisibility(View.GONE);

        Button clearTool = new Button(this);
        clearTool.setText("削除");
        clearTool.setTextSize(12);
        clearTool.setMinHeight(0);
        clearTool.setPadding(4, 0, 4, 0);
        clearTool.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                synchronized (LOGS) {
                    LOGS.clear();
                }
                refreshLogs();
            }
        });
        miscRow.addView(clearTool, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        toolsPanel.addView(miscRow);

        LinearLayout proRow = new LinearLayout(this);
        proRow.setOrientation(LinearLayout.HORIZONTAL);

        proRow.addView(notificationAccess, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        Button proactiveOn = new Button(this);
        proactiveOn.setVisibility(View.GONE);
        proactiveOn.setText("PRO ON");
        proactiveOn.setTextSize(12);
        proactiveOn.setMinHeight(0);
        proactiveOn.setPadding(4, 0, 4, 0);
        proactiveOn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                synchronized (MainActivity.class) {
                    pendingControl = "pro_on";
                }
                addAiLog("操作: PRO ON");
            }
        });
        proRow.addView(proactiveOn, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        Button proactiveOff = new Button(this);
        proactiveOff.setVisibility(View.GONE);
        proactiveOff.setText("PRO OFF");
        proactiveOff.setTextSize(12);
        proactiveOff.setMinHeight(0);
        proactiveOff.setPadding(4, 0, 4, 0);
        proactiveOff.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                synchronized (MainActivity.class) {
                    pendingControl = "pro_off";
                }
                addAiLog("操作: PRO OFF");
            }
        });
        proRow.addView(proactiveOff, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        toolsPanel.addView(proRow);

        LinearLayout wifiRow = new LinearLayout(this);
        wifiRow.setOrientation(LinearLayout.HORIZONTAL);

        Button wifiOn = new Button(this);
        wifiOn.setText("WiFi ON");
        wifiOn.setTextSize(12);
        wifiOn.setMinHeight(0);
        wifiOn.setPadding(4, 0, 4, 0);
        wifiOn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                sendControl("wifi_on", "グラスWiFi ON");
            }
        });
        wifiRow.addView(wifiOn, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        Button wifiReconnect = new Button(this);
        wifiReconnect.setText("再接続");
        wifiReconnect.setTextSize(12);
        wifiReconnect.setMinHeight(0);
        wifiReconnect.setPadding(4, 0, 4, 0);
        wifiReconnect.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                sendControl("wifi_reconnect", "グラスWiFi再接続");
            }
        });
        wifiRow.addView(wifiReconnect, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        Button wifiStatus = new Button(this);
        wifiStatus.setText("状態");
        wifiStatus.setTextSize(12);
        wifiStatus.setMinHeight(0);
        wifiStatus.setPadding(4, 0, 4, 0);
        wifiStatus.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                sendControl("wifi_status", "グラスWiFi状態確認");
            }
        });
        wifiRow.addView(wifiStatus, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        toolsPanel.addView(wifiRow);

        LinearLayout launchRow = new LinearLayout(this);
        launchRow.setOrientation(LinearLayout.HORIZONTAL);

        Button openAi = new Button(this);
        openAi.setText("AI起動");
        openAi.setTextSize(12);
        openAi.setMinHeight(0);
        openAi.setPadding(4, 0, 4, 0);
        openAi.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                sendControl("open_ai", "RokidKeyboardAI起動");
            }
        });
        launchRow.addView(openAi, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        Button openManager = new Button(this);
        openManager.setText("Manager");
        openManager.setTextSize(12);
        openManager.setMinHeight(0);
        openManager.setPadding(4, 0, 4, 0);
        openManager.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                sendControl("open_manager", "RokidManager起動");
            }
        });
        launchRow.addView(openManager, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        toolsPanel.addView(launchRow);
        root.addView(toolsPanel);

        logView = new TextView(this);
        logView.setTextSize(13);
        logView.setTextColor(Color.DKGRAY);
        logView.setPadding(0, 8, 0, 0);
        logView.setTextIsSelectable(true);
        ScrollView logScroll = new ScrollView(this);
        logScroll.addView(logView);
        root.addView(logScroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(root);
        updateStatus("準備中", "カレンダー権限を確認しています。\nメールは通知アクセス許可後に読めます。");
        refreshCustomInfo();
        refreshLogs();
    }

    private void refreshCustomInfo() {
        if (customInfo == null || customInput == null) return;
        String saved = getPreferences().getString(KEY_CUSTOM, "");
        if (saved == null || saved.trim().length() == 0) {
            customInfo.setText("現在のカスタム情報: 未設定\n下の欄に入力して保存すると、グラス側Geminiへ反映されます。");
        } else {
            customInfo.setText("現在のカスタム情報:\n" + saved.trim());
        }
        if (customPanel != null && customPanel.getVisibility() == View.VISIBLE) {
            customInput.setText(saved == null ? "" : saved);
        }
    }

    private void ensureCalendarPermission() {
        ArrayList<String> missingExtra = new ArrayList<String>();
        if (checkSelfPermission(Manifest.permission.READ_CALENDAR)
                != PackageManager.PERMISSION_GRANTED) {
            missingExtra.add(Manifest.permission.READ_CALENDAR);
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            missingExtra.add(Manifest.permission.RECORD_AUDIO);
        }
        if (!missingExtra.isEmpty()) {
            requestPermissions(missingExtra.toArray(new String[missingExtra.size()]), 10);
            updateStatus("権限待ち", "カレンダーと音声認識の権限を許可してください。");
            return;
        }
        if (checkSelfPermission(Manifest.permission.READ_CALENDAR)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] { Manifest.permission.READ_CALENDAR }, 10);
            updateStatus("権限待ち", "表示された画面でカレンダーの読み取りを許可してください。");
            return;
        }
        startServer();
    }

    private void sendControl(String control, String label) {
        synchronized (MainActivity.class) {
            pendingControl = control;
        }
        updateStatus("操作待ち", label + " をグラスへ送ります");
        addAiLog("操作: " + label);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        ensureCalendarPermission();
    }

    private void startServer() {
        if (running) return;
        running = true;
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    serverSocket = new ServerSocket(PORT, 20, InetAddress.getByName("0.0.0.0"));
                    final String ip = getWifiIp();
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            updateStatus("起動中",
                                    "グラスから接続できます。\nhttp://" + ip + ":" + PORT + "/today");
                        }
                    });
                    while (running) {
                        handleClient(serverSocket.accept());
                    }
                } catch (final Exception error) {
                    if (running) {
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                updateStatus("停止しました", error.getMessage());
                            }
                        });
                    }
                }
            }
        }, "CalendarServer").start();
    }

    private void handleClient(Socket socket) {
        try {
            BufferedReader reader = new BufferedReader(
                    new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            String request = reader.readLine();
            boolean today = request != null && request.startsWith("GET /today");
            boolean schedule = request != null && request.startsWith("GET /schedule");
            boolean mail = request != null && request.startsWith("GET /mail");
            boolean news = request != null && request.startsWith("GET /news");
            boolean command = request != null && request.startsWith("GET /command");
            boolean ackCommand = request != null && request.startsWith("GET /ack_command");
            boolean control = request != null && request.startsWith("GET /control");
            boolean log = request != null && request.startsWith("GET /log");
            boolean postLog = request != null && request.startsWith("POST /log");
            boolean custom = request != null && request.startsWith("GET /custom");
            boolean stt = request != null && request.startsWith("POST /stt");
            String bodyText = readRequestBody(reader);
            String body = today ? buildTodayJson().toString()
                    : schedule ? buildScheduleJson(parseIntQuery(request, "offset", 0),
                            parseIntQuery(request, "days", 1),
                            parseStringQuery(request, "q", "")).toString()
                    : mail ? buildMailJson().toString()
                    : news ? buildNewsJson(parseStringQuery(request, "q", "")).toString()
                    : command ? buildCommandJson().toString()
                    : ackCommand ? buildAckCommandJson().toString()
                    : control ? buildControlJson().toString()
                    : postLog ? buildPostLogResult(bodyText).toString()
                    : log ? buildLogResult(request).toString()
                    : custom ? buildCustomJson().toString()
                    : stt ? buildSpeechTextJson(bodyText).toString()
                    : "{\"ok\":true}";
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            OutputStream out = socket.getOutputStream();
            out.write(("HTTP/1.1 200 OK\r\n"
                    + "Content-Type: application/json; charset=utf-8\r\n"
                    + "Cache-Control: no-store\r\n"
                    + "Connection: close\r\n"
                    + "Content-Length: " + bytes.length + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
            out.write(bytes);
            out.flush();
        } catch (Exception ignored) {
        } finally {
            try {
                socket.close();
            } catch (Exception ignored) {
            }
        }
    }

    private JSONObject buildSpeechTextJson(String bodyText) throws Exception {
        JSONObject root = new JSONObject();
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            root.put("ok", false);
            root.put("error", "record_audio_permission_missing");
            return root;
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            root.put("ok", false);
            root.put("error", "speech_recognizer_not_available");
            return root;
        }
        JSONObject request = new JSONObject(bodyText == null || bodyText.trim().length() == 0 ? "{}" : bodyText);
        String encoded = request.optString("pcm", "");
        int sampleRate = request.optInt("sampleRate", 16000);
        if (encoded.length() == 0) {
            root.put("ok", false);
            root.put("error", "empty_audio");
            return root;
        }
        byte[] pcm = Base64.decode(encoded, Base64.NO_WRAP);
        if (pcm == null || pcm.length < 8000) {
            root.put("ok", false);
            root.put("error", "audio_too_short");
            return root;
        }
        String transcript;
        try {
            transcript = transcribePcmWithSpeechRecognizer(pcm, sampleRate);
        } catch (Exception e) {
            root.put("ok", false);
            root.put("error", e.getMessage() == null ? "speech_failed" : e.getMessage());
            return root;
        }
        root.put("ok", transcript.length() > 0);
        root.put("transcript", transcript);
        if (transcript.length() == 0) {
            root.put("error", "no_match");
        }
        addAiLog("音声入力: " + shortText(transcript.length() == 0 ? "(聞き取りなし)" : transcript, 160));
        return root;
    }

    private String transcribePcmWithSpeechRecognizer(final byte[] pcm, final int sampleRate) throws Exception {
        final CountDownLatch latch = new CountDownLatch(1);
        final String[] result = new String[] { "" };
        final String[] error = new String[] { "" };
        final SpeechRecognizer[] recognizerHolder = new SpeechRecognizer[1];
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                try {
                    final SpeechRecognizer recognizer = SpeechRecognizer.createSpeechRecognizer(MainActivity.this);
                    recognizerHolder[0] = recognizer;
                    final ParcelFileDescriptor[] pipe = ParcelFileDescriptor.createPipe();
                    final ParcelFileDescriptor readSide = pipe[0];
                    final ParcelFileDescriptor writeSide = pipe[1];
                    recognizer.setRecognitionListener(new RecognitionListener() {
                        @Override
                        public void onReadyForSpeech(Bundle params) {
                            updateStatus("音声認識中", "グラスから届いた音声を文字起こししています。");
                        }

                        @Override
                        public void onBeginningOfSpeech() {
                        }

                        @Override
                        public void onRmsChanged(float rmsdB) {
                        }

                        @Override
                        public void onBufferReceived(byte[] buffer) {
                        }

                        @Override
                        public void onEndOfSpeech() {
                        }

                        @Override
                        public void onError(int code) {
                            error[0] = speechErrorText(code);
                            try {
                                recognizer.destroy();
                            } catch (Exception ignored) {
                            }
                            latch.countDown();
                        }

                        @Override
                        public void onResults(Bundle results) {
                            ArrayList<String> list = results == null ? null
                                    : results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                            if (list != null && !list.isEmpty() && list.get(0) != null) {
                                result[0] = list.get(0).trim();
                            }
                            try {
                                recognizer.destroy();
                            } catch (Exception ignored) {
                            }
                            latch.countDown();
                        }

                        @Override
                        public void onPartialResults(Bundle partialResults) {
                        }

                        @Override
                        public void onEvent(int eventType, Bundle params) {
                        }
                    });
                    Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
                    intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
                    intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ja-JP");
                    intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ja-JP");
                    intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3);
                    intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false);
                    intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, readSide);
                    intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT);
                    intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1);
                    intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, sampleRate);
                    intent.putExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION, RecognizerIntent.EXTRA_AUDIO_SOURCE);
                    recognizer.startListening(intent);
                    new Thread(new Runnable() {
                        @Override
                        public void run() {
                            try {
                                OutputStream out = new ParcelFileDescriptor.AutoCloseOutputStream(writeSide);
                                out.write(pcm);
                                out.flush();
                                out.close();
                            } catch (Exception e) {
                                error[0] = "audio_pipe_error: " + e.getMessage();
                                latch.countDown();
                            }
                        }
                    }, "PhoneSttAudioWriter").start();
                } catch (Exception e) {
                    error[0] = e.getMessage();
                    latch.countDown();
                }
            }
        });
        boolean completed = latch.await(14, TimeUnit.SECONDS);
        if (!completed) {
            final SpeechRecognizer recognizer = recognizerHolder[0];
            if (recognizer != null) {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            recognizer.cancel();
                            recognizer.destroy();
                        } catch (Exception ignored) {
                        }
                    }
                });
            }
            throw new IllegalStateException("speech_timeout");
        }
        if (result[0].length() == 0 && error[0].length() > 0) {
            throw new IllegalStateException(error[0]);
        }
        return result[0];
    }

    private String speechErrorText(int code) {
        if (code == SpeechRecognizer.ERROR_AUDIO) {
            return "スマホ側の音声入力エラーです。";
        }
        if (code == SpeechRecognizer.ERROR_CLIENT) {
            return "スマホ側の音声認識サービスを開始できませんでした。";
        }
        if (code == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
            return "スマホ側のマイク権限がありません。";
        }
        if (code == SpeechRecognizer.ERROR_NETWORK || code == SpeechRecognizer.ERROR_NETWORK_TIMEOUT) {
            return "スマホ側の音声認識サービスがネットワークに接続できません。";
        }
        if (code == SpeechRecognizer.ERROR_NO_MATCH) {
            return "スマホ側で聞き取れる音声が見つかりませんでした。少し長めにはっきり話してください。";
        }
        if (code == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) {
            return "スマホ側の音声認識サービスが使用中です。少し待ってください。";
        }
        if (code == SpeechRecognizer.ERROR_SERVER) {
            return "スマホ側の音声認識サービスでエラーが起きました。";
        }
        if (code == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
            return "スマホ側で話し始めを検出できませんでした。";
        }
        return "スマホ側音声認識エラー: " + code;
    }

    private JSONObject buildTodayJson() throws Exception {
        return buildScheduleJson(0, 1);
    }

    private JSONObject buildScheduleJson(int offsetDays, int days) throws Exception {
        return buildScheduleJson(offsetDays, days, "");
    }

    private JSONObject buildScheduleJson(int offsetDays, int days, String query) throws Exception {
        int safeDays = Math.max(1, Math.min(days, 730));
        String safeQuery = safe(query).trim();
        long start = startOfDayOffsetMillis(offsetDays);
        long end = endOfDayOffsetMillis(offsetDays + safeDays - 1);
        Uri.Builder builder = CalendarContract.Instances.CONTENT_URI.buildUpon();
        android.content.ContentUris.appendId(builder, start);
        android.content.ContentUris.appendId(builder, end);
        String[] projection = new String[] {
                CalendarContract.Instances.TITLE,
                CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.END,
                CalendarContract.Instances.ALL_DAY,
                CalendarContract.Instances.EVENT_LOCATION,
                CalendarContract.Instances.CALENDAR_DISPLAY_NAME
        };
        Cursor cursor = getContentResolver().query(builder.build(), projection,
                CalendarContract.Instances.VISIBLE + "!=0",
                null,
                CalendarContract.Instances.BEGIN + " ASC");

        JSONArray events = new JSONArray();
        if (cursor != null) {
            try {
                while (cursor.moveToNext()) {
                    JSONObject event = new JSONObject();
                    event.put("title", shortText(cursor.getString(0), 60));
                    event.put("begin", cursor.getLong(1));
                    event.put("end", cursor.getLong(2));
                    event.put("allDay", cursor.getInt(3) != 0);
                    event.put("location", shortText(cursor.getString(4), 40));
                    event.put("calendar", safe(cursor.getString(5)));
                    if (matchesScheduleQuery(event, safeQuery)) {
                        events.put(event);
                    }
                }
            } finally {
                cursor.close();
            }
        }

        JSONObject root = new JSONObject();
        root.put("ok", true);
        root.put("timezone", TimeZone.getDefault().getID());
        root.put("date", DateFormat.format("yyyy-MM-dd", start).toString());
        root.put("startDate", DateFormat.format("yyyy-MM-dd", start).toString());
        root.put("endDate", DateFormat.format("yyyy-MM-dd", end).toString());
        root.put("offsetDays", offsetDays);
        root.put("days", safeDays);
        root.put("query", safeQuery);
        root.put("events", events);
        return root;
    }

    private boolean matchesScheduleQuery(JSONObject event, String query) {
        if (query == null || query.trim().length() == 0) {
            return true;
        }
        String haystack = (event.optString("title", "") + " "
                + event.optString("location", "") + " "
                + event.optString("calendar", "")).toLowerCase(Locale.JAPAN);
        String normalized = query.toLowerCase(Locale.JAPAN).trim();
        if (normalized.contains("病院")) {
            String[] hospitalWords = new String[] {
                    "病院", "医療", "医療センター", "クリニック",
                    "診察", "治療", "検査", "MRI", "CT",
                    "カンファレンス"
            };
            for (String word : hospitalWords) {
                if (haystack.contains(word.toLowerCase(Locale.JAPAN))) {
                    return true;
                }
            }
        }
        String[] words = normalized.split("[\\s　,、]+");
        for (String word : words) {
            if (word.length() > 0 && haystack.contains(word)) {
                return true;
            }
        }
        return false;
    }

    private JSONObject buildControlJson() throws Exception {
        JSONObject root = new JSONObject();
        String control;
        synchronized (MainActivity.class) {
            control = pendingControl;
            pendingControl = "";
        }
        root.put("ok", true);
        root.put("control", control == null ? "" : control);
        return root;
    }

    private String readRequestBody(BufferedReader reader) throws Exception {
        int contentLength = 0;
        String line;
        while ((line = reader.readLine()) != null && line.length() > 0) {
            String lower = line.toLowerCase(Locale.US);
            if (lower.startsWith("content-length:")) {
                try {
                    contentLength = Integer.parseInt(line.substring(line.indexOf(':') + 1).trim());
                } catch (Exception ignored) {
                }
            }
        }
        if (contentLength <= 0) {
            return "";
        }
        char[] chars = new char[contentLength];
        int offset = 0;
        while (offset < contentLength) {
            int read = reader.read(chars, offset, contentLength - offset);
            if (read < 0) break;
            offset += read;
        }
        return new String(chars, 0, offset);
    }

    private JSONObject buildCommandJson() throws Exception {
        JSONObject root = new JSONObject();
        String command;
        synchronized (MainActivity.class) {
            command = pendingCommand;
        }
        if ((command == null || command.length() == 0) && activeActivity != null) {
            command = activeActivity.getPreferences().getString(KEY_PENDING_COMMAND, "");
        }
        root.put("ok", true);
        root.put("command", command == null ? "" : command);
        return root;
    }

    private JSONObject buildAckCommandJson() throws Exception {
        JSONObject root = new JSONObject();
        synchronized (MainActivity.class) {
            pendingCommand = "";
        }
        if (activeActivity != null) {
            activeActivity.getPreferences().edit().remove(KEY_PENDING_COMMAND).apply();
            activeActivity.runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    activeActivity.updateStatus("受信済み", "グラスがスマホ入力を受け取りました");
                }
            });
        }
        root.put("ok", true);
        root.put("ack", true);
        return root;
    }

    private JSONObject buildPostLogResult(String bodyText) throws Exception {
        if (bodyText != null && bodyText.length() > 0) {
            String kind;
            String message;
            if (bodyText.trim().startsWith("{")) {
                JSONObject body = new JSONObject(bodyText);
                kind = body.optString("kind", "");
                message = body.optString("message", "");
            } else {
                kind = formValue(bodyText, "kind");
                message = formValue(bodyText, "message");
            }
            if (message.length() > 0 && isAiLogKind(kind)) {
                addAiLog((kind.length() > 0 ? kind + ": " : "") + message);
            }
        }
        JSONObject root = new JSONObject();
        root.put("ok", true);
        return root;
    }

    private String formValue(String bodyText, String key) {
        try {
            String[] parts = bodyText.split("&");
            for (String part : parts) {
                int eq = part.indexOf('=');
                String name = eq < 0 ? part : part.substring(0, eq);
                if (key.equals(name)) {
                    String value = eq < 0 ? "" : part.substring(eq + 1);
                    return URLDecoder.decode(value, "UTF-8");
                }
            }
        } catch (Exception ignored) {
        }
        return "";
    }

    private JSONObject buildCustomJson() throws Exception {
        JSONObject root = new JSONObject();
        String custom;
        synchronized (MainActivity.class) {
            custom = pendingCustomInstructions;
            pendingCustomInstructions = "";
        }
        root.put("ok", true);
        root.put("custom", custom == null ? "" : custom);
        return root;
    }

    private JSONObject buildLogResult(String request) throws Exception {
        String message = queryParam(request, "message");
        String kind = queryParam(request, "kind");
        if (message.length() > 0 && isAiLogKind(kind)) {
            addAiLog((kind.length() > 0 ? kind + ": " : "") + message);
        }
        JSONObject root = new JSONObject();
        root.put("ok", true);
        return root;
    }

    private String queryParam(String request, String key) {
        try {
            int start = request.indexOf(' ');
            int end = request.indexOf(' ', start + 1);
            if (start < 0 || end < 0) return "";
            String path = request.substring(start + 1, end);
            int queryStart = path.indexOf('?');
            if (queryStart < 0) return "";
            String[] parts = path.substring(queryStart + 1).split("&");
            for (String part : parts) {
                int eq = part.indexOf('=');
                String name = eq < 0 ? part : part.substring(0, eq);
                if (key.equals(name)) {
                    String value = eq < 0 ? "" : part.substring(eq + 1);
                    return URLDecoder.decode(value, "UTF-8");
                }
            }
        } catch (Exception ignored) {
        }
        return "";
    }

    private JSONObject buildMailJson() throws Exception {
        JSONObject root = new JSONObject();
        root.put("ok", true);
        root.put("timezone", TimeZone.getDefault().getID());
        root.put("date", DateFormat.format("yyyy-MM-dd", System.currentTimeMillis()).toString());
        root.put("source", "android_notifications");
        root.put("note", "Gmailなどの通知から取得した新着メール概要です。通知アクセス許可後の通知が対象です。");
        JSONArray mails = MailNotificationService.recentMailJson();
        root.put("mails", mails);
        return root;
    }

    private JSONObject buildNewsJson(String query) throws Exception {
        String safeQuery = safe(query).trim();
        String feedUrl;
        if (safeQuery.length() > 0) {
            feedUrl = "https://news.google.com/rss/search?q="
                    + URLEncoder.encode(safeQuery, "UTF-8")
                    + "&hl=ja&gl=JP&ceid=JP:ja";
        } else {
            feedUrl = "https://news.google.com/rss?hl=ja&gl=JP&ceid=JP:ja";
        }
        String xml = fetchText(feedUrl);
        JSONArray articles = parseNewsRss(xml, 8);
        JSONObject root = new JSONObject();
        root.put("ok", true);
        root.put("timezone", TimeZone.getDefault().getID());
        root.put("date", DateFormat.format("yyyy-MM-dd HH:mm", System.currentTimeMillis()).toString());
        root.put("source", "Google News RSS");
        root.put("query", safeQuery);
        root.put("articles", articles);
        return root;
    }

    private JSONArray parseNewsRss(String xml, int maxItems) throws Exception {
        JSONArray articles = new JSONArray();
        Matcher matcher = Pattern.compile("<item>(.*?)</item>", Pattern.DOTALL).matcher(safe(xml));
        while (matcher.find() && articles.length() < maxItems) {
            String item = matcher.group(1);
            String title = decodeXml(extractXml(item, "title"));
            String link = decodeXml(extractXml(item, "link"));
            String pubDate = decodeXml(extractXml(item, "pubDate"));
            String source = "";
            int sep = title.lastIndexOf(" - ");
            if (sep > 0 && sep < title.length() - 3) {
                source = title.substring(sep + 3).trim();
                title = title.substring(0, sep).trim();
            }
            JSONObject article = new JSONObject();
            article.put("title", shortText(title, 90));
            article.put("source", shortText(source, 30));
            article.put("published", shortText(pubDate, 40));
            article.put("link", shortText(link, 180));
            articles.put(article);
        }
        return articles;
    }

    private String extractXml(String text, String tag) {
        Matcher matcher = Pattern.compile("<" + tag + "[^>]*>(.*?)</" + tag + ">",
                Pattern.DOTALL).matcher(safe(text));
        if (!matcher.find()) {
            return "";
        }
        return matcher.group(1).replaceAll("<!\\[CDATA\\[(.*?)\\]\\]>", "$1").trim();
    }

    private String decodeXml(String value) {
        return safe(value)
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&apos;", "'");
    }

    private String fetchText(String urlText) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(urlText).openConnection();
        connection.setConnectTimeout(7000);
        connection.setReadTimeout(7000);
        connection.setRequestProperty("User-Agent", "RokidSecretary/1.0");
        int code = connection.getResponseCode();
        InputStream stream = code >= 200 && code < 300
                ? connection.getInputStream() : connection.getErrorStream();
        BufferedReader reader = new BufferedReader(
                new InputStreamReader(stream, StandardCharsets.UTF_8));
        StringBuilder builder = new StringBuilder();
        String line;
        while ((line = reader.readLine()) != null) {
            builder.append(line).append('\n');
        }
        reader.close();
        connection.disconnect();
        if (code < 200 || code >= 300) {
            throw new IllegalStateException("news fetch failed: " + code);
        }
        return builder.toString();
    }

    private String safe(String value) {
        return value == null ? "" : value;
    }

    private String shortText(String value, int max) {
        String text = safe(value)
                .replace('\n', ' ')
                .replace('\r', ' ')
                .replaceAll("\\s+", " ")
                .trim();
        if (text.length() <= max) {
            return text;
        }
        return text.substring(0, max) + "…";
    }

    private int parseIntQuery(String request, String key, int fallback) {
        try {
            if (request == null) {
                return fallback;
            }
            int pathStart = request.indexOf(' ');
            int pathEnd = request.indexOf(' ', pathStart + 1);
            if (pathStart < 0 || pathEnd <= pathStart) {
                return fallback;
            }
            String path = request.substring(pathStart + 1, pathEnd);
            int queryIndex = path.indexOf('?');
            if (queryIndex < 0) {
                return fallback;
            }
            String[] pairs = path.substring(queryIndex + 1).split("&");
            for (String pair : pairs) {
                int eq = pair.indexOf('=');
                if (eq <= 0) {
                    continue;
                }
                String name = URLDecoder.decode(pair.substring(0, eq), "UTF-8");
                if (key.equals(name)) {
                    return Integer.parseInt(URLDecoder.decode(pair.substring(eq + 1), "UTF-8"));
                }
            }
        } catch (Exception ignored) {
        }
        return fallback;
    }

    private String parseStringQuery(String request, String key, String fallback) {
        try {
            if (request == null) {
                return fallback;
            }
            int pathStart = request.indexOf(' ');
            int pathEnd = request.indexOf(' ', pathStart + 1);
            if (pathStart < 0 || pathEnd <= pathStart) {
                return fallback;
            }
            String path = request.substring(pathStart + 1, pathEnd);
            int queryIndex = path.indexOf('?');
            if (queryIndex < 0) {
                return fallback;
            }
            String[] pairs = path.substring(queryIndex + 1).split("&");
            for (String pair : pairs) {
                int eq = pair.indexOf('=');
                if (eq <= 0) {
                    continue;
                }
                String name = URLDecoder.decode(pair.substring(0, eq), "UTF-8");
                if (key.equals(name)) {
                    return URLDecoder.decode(pair.substring(eq + 1), "UTF-8");
                }
            }
        } catch (Exception ignored) {
        }
        return fallback;
    }

    private long startOfTodayMillis() {
        return startOfDayOffsetMillis(0);
    }

    private long startOfDayOffsetMillis(int offsetDays) {
        Calendar cal = Calendar.getInstance();
        cal.add(Calendar.DAY_OF_YEAR, offsetDays);
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        return cal.getTimeInMillis();
    }

    private long endOfTodayMillis() {
        return endOfDayOffsetMillis(0);
    }

    private long endOfDayOffsetMillis(int offsetDays) {
        Calendar cal = Calendar.getInstance();
        cal.add(Calendar.DAY_OF_YEAR, offsetDays);
        cal.set(Calendar.HOUR_OF_DAY, 23);
        cal.set(Calendar.MINUTE, 59);
        cal.set(Calendar.SECOND, 59);
        cal.set(Calendar.MILLISECOND, 999);
        return cal.getTimeInMillis();
    }

    private String getWifiIp() {
        try {
            for (NetworkInterface networkInterface : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                for (java.net.InetAddress address : Collections.list(networkInterface.getInetAddresses())) {
                    if (!address.isLoopbackAddress() && address instanceof Inet4Address) {
                        String ip = address.getHostAddress();
                        if (ip != null
                                && !ip.startsWith("127.")
                                && !ip.startsWith("169.254.")) {
                            return ip;
                        }
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return "スマホのWi-Fi IP";
    }

    private void updateStatus(String title, String message) {
        status.setText(title);
        details.setText(message + " / MAILで通知アクセス設定");
        refreshLogs();
    }

    private SharedPreferences getPreferences() {
        return getSharedPreferences(PREFS, MODE_PRIVATE);
    }

    public static void addLog(String message) {
        addAiLog(message);
    }

    public static void addAiLog(String message) {
        String time = new SimpleDateFormat("HH:mm:ss", Locale.JAPAN).format(new Date());
        synchronized (LOGS) {
            LOGS.add(0, time + " " + message);
            while (LOGS.size() > MAX_LOGS) {
                LOGS.remove(LOGS.size() - 1);
            }
        }
        final MainActivity activity = activeActivity;
        if (activity != null) {
            activity.runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    activity.refreshLogs();
                }
            });
        }
    }

    private void refreshLogs() {
        if (logView == null) return;
        StringBuilder builder = new StringBuilder();
        builder.append("AI会話ログ\n");
        synchronized (LOGS) {
            if (LOGS.isEmpty()) {
                builder.append("まだログはありません。");
            } else {
                int count = LOGS.size();
                for (int i = 0; i < count; i++) {
                    builder.append(LOGS.get(i)).append('\n');
                }
            }
        }
        logView.setText(builder.toString());
    }

    private boolean isAiLogKind(String kind) {
        return "ユーザー".equals(kind)
                || "ユーザー音声".equals(kind)
                || "Gemini".equals(kind)
                || "直接回答".equals(kind)
                || "カスタム指示".equals(kind)
                || "操作".equals(kind);
    }
}
