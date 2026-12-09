package com.mahdi.gpt;

import android.os.Bundle;
import android.view.View;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.Animation;
import android.view.animation.AnimationUtils;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class Main extends Activity {
    private RecyclerView chatRecyclerView;
    private ChatAdapter chatAdapter;
    private List<Message> messages = new ArrayList<>();
    private EditText inputEditText;
    private ImageButton sendButton;
    private ScrollView scrollView;
    private LinearLayout typingIndicator;
    private ExecutorService executor = Executors.newSingleThreadExecutor();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        chatRecyclerView = findViewById(R.id.chatRecyclerView);
        inputEditText = findViewById(R.id.inputEditText);
        sendButton = findViewById(R.id.sendButton);
        scrollView = findViewById(R.id.scrollView);
        typingIndicator = findViewById(R.id.typingIndicator);

        chatAdapter = new ChatAdapter(messages);
        chatRecyclerView.setLayoutManager(new LinearLayoutManager(this));
        chatRecyclerView.setAdapter(chatAdapter);

        addBotMessage("مرحباً! أنا mahdi gpt - مساعدك الذكي لبناء المشاريع الضخمة وتطبيقات APK من الصفر للاحتراف.\n\nاخبرني بما تريد بناؤه وسأبدأ فوراً.");

        sendButton.setOnClickListener(v -> sendMessage());
        inputEditText.setOnEditorActionListener((v, actionId, event) -> {
            sendMessage();
            return true;
        });
    }

    private void sendMessage() {
        String text = inputEditText.getText().toString().trim();
        if (text.isEmpty()) return;

        addUserMessage(text);
        inputEditText.setText("");
        showTyping(true);

        executor.execute(() -> {
            String response = generateResponse(text);
            runOnUiThread(() -> {
                showTyping(false);
                addBotMessage(response);
            });
        });
    }

    private String generateResponse(String input) {
        String lower = input.toLowerCase();
        
        if (lower.contains("بناء") || lower.contains("مشروع") || lower.contains("تطبيق") || lower.contains("apk")) {
            return "سأبني لك تطبيق APK كامل واحترافي. أخبرني بالتفاصيل:\n\n1. اسم التطبيق\n2. فكرة التطبيق ووظائفه\n3. الألوان المفضلة\n4. الميزات المطلوبة\n\nمثال: \"تطبيق متجر إلكتروني باسم MahdiShop مع سلة مشتريات ودفع\"\n\nسأولد الكود الكامل وأبني الـ APK فوراً.";
        } else if (lower.contains("كود") || lower.contains("برمجة") || lower.contains("تطوير")) {
            return "أستطيع كتابة أي كود تحتاجه:\n- تطبيقات Android (Kotlin/Java)\n- تطبيقات iOS (Swift)\n- Backend (Node.js, Python, Go)\n- Frontend (React, Vue, Flutter)\n- قواعد بيانات\n- APIs و Microservices\n\nاكتب طلبك بالتفصيل وسأقدم الكود كاملاً ومنظماً.";
        } else if (lower.contains("تصميم") || lower.contains("ui") || lower.contains("واجهة")) {
            return "أصمم واجهات عصرية ومتحركة:\n- Material Design 3 / Material You\n- Animations & Transitions سلسة\n- Dark/Light Mode تلقائي\n- Responsive لجميع الأحجام\n- Motion Design متقدم\n\nصف لي الواجهة وسأرسمها بالكود.";
        } else if (lower.contains("مرحبا") || lower.contains("أهلاً") || lower.contains("سلام")) {
            return "أهلاً بك! كيف يمكنني مساعدتك اليوم في بناء مشروعك القادم؟";
        } else {
            return "فهمت طلبك: \"" + input + "\"\n\nبصفتي mahdi gpt المتخصص في بناء المشاريع الضخمة وتطبيقات APK، سأحلل طلبك وأقدم لك:\n\n✅ خطة عمل مفصلة\n✅ كود كامل ومنظم\n✅ أفضل الممارسات الحديثة\n✅ بناء APK جاهز للنشر\n\nأخبرني بالمزيد من التفاصيل لأبدأ البناء فوراً.";
        }
    }

    private void addUserMessage(String text) {
        messages.add(new Message(text, true));
        chatAdapter.notifyItemInserted(messages.size() - 1);
        scrollToBottom();
    }

    private void addBotMessage(String text) {
        messages.add(new Message(text, false));
        chatAdapter.notifyItemInserted(messages.size() - 1);
        scrollToBottom();
    }

    private void showTyping(boolean show) {
        typingIndicator.setVisibility(show ? View.VISIBLE : View.GONE);
        if (show) scrollToBottom();
    }

    private void scrollToBottom() {
        chatRecyclerView.post(() -> chatRecyclerView.scrollToPosition(messages.size() - 1));
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executor.shutdown();
    }

    static class Message {
        String text;
        boolean isUser;
        Message(String text, boolean isUser) {
            this.text = text;
            this.isUser = isUser;
        }
    }

    class ChatAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
        private static final int TYPE_USER = 1;
        private static final int TYPE_BOT = 2;
        private List<Message> items;

        ChatAdapter(List<Message> items) { this.items = items; }

        @Override
        public int getItemViewType(int position) {
            return items.get(position).isUser ? TYPE_USER : TYPE_BOT;
        }

        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(android.view.ViewGroup parent, int viewType) {
            android.view.View view = getLayoutInflater().inflate(
                viewType == TYPE_USER ? R.layout.item_message_user : R.layout.item_message_bot,
                parent, false);
            return new MessageViewHolder(view);
        }

        @Override
        public void onBindViewHolder(RecyclerView.ViewHolder holder, int position) {
            Message msg = items.get(position);
            ((MessageViewHolder) holder).bind(msg);
        }

        @Override
        public int getItemCount() { return items.size(); }

        class MessageViewHolder extends RecyclerView.ViewHolder {
            TextView messageText;
            MessageViewHolder(android.view.View itemView) {
                super(itemView);
                messageText = itemView.findViewById(R.id.messageText);
            }
            void bind(Message msg) {
                messageText.setText(msg.text);
                itemView.setAlpha(0f);
                itemView.animate().alpha(1f).setDuration(300).setInterpolator(new AccelerateDecelerateInterpolator()).start();
            }
        }
    }
}