#!/usr/bin/env python3
"""Generates SkillCatalogExtra.java: guidance-playbook skill rows for HeroesGPT.

Every row follows SkillCatalog's format: id|category|description|keywords|tool.
Descriptions are honest guidance text (no tool claims), bilingual keywords are
derived from the topic and the variant. Ids are unique by construction.
"""
import re

# (slug, en label, ar label, category, en keywords, ar keywords)
TOPICS = [
    ("java", "Java", "جافا", "build", "java,jvm", "جافا"),
    ("kotlin", "Kotlin", "كوتلن", "build", "kotlin", "كوتلن"),
    ("python", "Python", "بايثون", "build", "python", "بايثون"),
    ("javascript", "JavaScript", "جافاسكربت", "web", "javascript,js", "جافاسكربت"),
    ("typescript", "TypeScript", "تايب سكربت", "web", "typescript", "تايب سكربت"),
    ("csharp", "C#", "سي شارب", "build", "csharp,c#", "سي شارب"),
    ("cpp", "C++", "سي بلس بلس", "build", "cpp,c++", "سي بلس"),
    ("rust", "Rust", "رست", "build", "rust", "رست"),
    ("go", "Go", "جو", "build", "golang,go", "جو"),
    ("swift", "Swift", "سويفت", "mobile", "swift,ios", "سويفت,آيفون"),
    ("dart", "Dart", "دارت", "mobile", "dart", "دارت"),
    ("php", "PHP", "بي إتش بي", "web", "php", "بي إتش بي"),
    ("ruby", "Ruby", "روبي", "build", "ruby", "روبي"),
    ("scala", "Scala", "سكالا", "build", "scala", "سكالا"),
    ("haskell", "Haskell", "هاسكل", "build", "haskell", "هاسكل"),
    ("gradle", "Gradle", "غرادل", "build", "gradle,build script", "غرادل"),
    ("maven", "Maven", "مافن", "build", "maven,pom", "مافن"),
    ("android-app", "Android app development", "تطبيقات أندرويد", "mobile", "android,apk,app", "أندرويد,تطبيق"),
    ("ios-app", "iOS app development", "تطبيقات iOS", "mobile", "ios,iphone,xcode", "آيفون"),
    ("flutter-app", "Flutter development", "تطبيقات فلاتر", "mobile", "flutter", "فلاتر"),
    ("react-native-app", "React Native development", "ريأكت نيتف", "mobile", "react native", "ريأكت نيتف"),
    ("jetpack-compose", "Jetpack Compose UI", "جيت باك كومبوز", "mobile", "compose,jetpack", "كومبوز"),
    ("react-web", "React web development", "ريأكت", "web", "react,jsx", "ريأكت"),
    ("vue-web", "Vue development", "فيو", "web", "vue", "فيو"),
    ("angular-web", "Angular development", "أنجولار", "web", "angular", "أنجولار"),
    ("svelte-web", "Svelte development", "سفلت", "web", "svelte", "سفلت"),
    ("nextjs", "Next.js development", "نكست جي إس", "web", "nextjs,next.js", "نكست"),
    ("nodejs", "Node.js backend", "نود جي إس", "web", "nodejs,node", "نود"),
    ("express-api", "Express API server", "خادم إكسبرس", "web", "express,node server", "إكسبرس"),
    ("django", "Django backend", "جانغو", "web", "django", "جانغو"),
    ("flask-api", "Flask API", "فلاسك", "web", "flask", "فلاسك"),
    ("fastapi", "FastAPI service", "فاست إيه بي آي", "web", "fastapi", "فاست إيه بي آي"),
    ("spring", "Spring Boot service", "سبرينغ بوت", "web", "spring,spring boot", "سبرينغ"),
    ("laravel", "Laravel backend", "لارافيل", "web", "laravel", "لارافيل"),
    ("rails", "Ruby on Rails", "ريلس", "web", "rails", "ريلس"),
    ("aspnet", "ASP.NET Core", "إيه إس بي دوت نت", "web", "aspnet,asp.net", "دوت نت"),
    ("html", "HTML structure", "اتش تي إم إل", "web", "html,markup", "اتش تي إم إل"),
    ("css", "CSS styling", "سي إس إس", "design", "css,stylesheet", "سي إس إس"),
    ("tailwind", "Tailwind CSS", "تيلويند", "design", "tailwind", "تيلويند"),
    ("sass", "Sass/SCSS", "ساس", "design", "sass,scss", "ساس"),
    ("responsive-design", "Responsive layout", "تصميم متجاوب", "design", "responsive,mobile web", "متجاوب"),
    ("flexbox", "Flexbox layout", "فليكس بوكس", "design", "flexbox", "فليكس بوكس"),
    ("css-grid", "CSS Grid layout", "شبكة سي إس إس", "design", "css grid", "شبكة"),
    ("webgl", "WebGL graphics", "ويب جي إل", "web", "webgl,3d web", "ويب جي إل"),
    ("canvas", "Canvas drawing", "كانفاس", "web", "canvas,2d drawing", "كانفاس"),
    ("svg", "SVG graphics", "إس في جي", "design", "svg,vector", "إس في جي,متجه"),
    ("pwa", "Progressive web apps", "تطبيقات ويب متقدمة", "web", "pwa,service worker", "تطبيق ويب"),
    ("web-accessibility", "Web accessibility", "إمكانية الوصول", "quality", "accessibility,a11y,wcag", "وصول,ذوي"),
    ("seo", "Search engine optimization", "تحسين محركات البحث", "web", "seo,search ranking", "سيو,بحث"),
    ("graphql", "GraphQL APIs", "جراف كيو إل", "data", "graphql", "جراف كيو إل"),
    ("rest-api", "REST API design", "تصميم REST", "data", "rest,api design", "واجهة برمجية"),
    ("websocket", "WebSockets and realtime", "ويب سوكت", "web", "websocket,realtime,sse", "ويب سوكت,فوري"),
    ("grpc", "gRPC services", "جي آر بي سي", "data", "grpc,proto", "جي آر بي سي"),
    ("microservices", "Microservices architecture", "معمارية الخدمات المصغرة", "core", "microservices", "خدمات مصغرة"),
    ("monolith", "Monolith architecture", "المعمارية الموحدة", "core", "monolith,modular monolith", "معمارية موحدة"),
    ("event-driven", "Event-driven architecture", "معمارية الأحداث", "core", "event driven,pubsub,kafka", "أحداث"),
    ("system-design", "System design", "تصميم الأنظمة", "core", "system design,scalability", "تصميم أنظمة,توسع"),
    ("distributed-systems", "Distributed systems", "الأنظمة الموزعة", "core", "distributed,consensus", "موزعة"),
    ("database-design", "Database schema design", "تصميم قواعد البيانات", "data", "database,schema,er model", "قاعدة بيانات,مخطط"),
    ("sql", "SQL querying", "استعلامات SQL", "data", "sql,query", "استعلام"),
    ("postgresql", "PostgreSQL", "بوستجرس", "data", "postgres,postgresql", "بوستجرس"),
    ("mysql", "MySQL", "ماي إس كيو إل", "data", "mysql,mariadb", "ماي إس كيو إل"),
    ("sqlite", "SQLite on device", "سكيولايت", "data", "sqlite,local db", "سكيولايت"),
    ("mongodb", "MongoDB", "مونغو دي بي", "data", "mongodb,nosql", "مونغو"),
    ("redis", "Redis caching", "ريديس", "data", "redis,cache", "ريديس,تخزين مؤقت"),
    ("elasticsearch", "Elasticsearch indexing", "إيلاستيك", "data", "elasticsearch,search index", "إيلاستيك"),
    ("bigquery", "BigQuery analytics", "بيج كويري", "data", "bigquery,warehouse", "بيج كويري"),
    ("data-modeling", "Data modeling", "نمذجة البيانات", "data", "data modeling,normalization", "نمذجة"),
    ("etl", "ETL pipelines", "خطوط ETL", "data", "etl,pipeline,ingest", "خط بيانات"),
    ("data-visualization", "Data visualization", "تصور البيانات", "data", "charts,visualization,dashboard", "رسوم بيانية,لوحة"),
    ("pandas", "pandas analysis", "تحليل بانداز", "data", "pandas,dataframe", "بانداز"),
    ("numpy", "NumPy computing", "نمباي", "data", "numpy,array", "نمباي"),
    ("statistics", "Applied statistics", "إحصاء تطبيقي", "data", "statistics,mean,regression", "إحصاء"),
    ("machine-learning", "Machine learning", "تعلم الآلة", "data", "machine learning,ml,model", "تعلم آلة"),
    ("deep-learning", "Deep learning", "التعلم العميق", "data", "deep learning,neural", "تعلم عميق"),
    ("pytorch", "PyTorch training", "باي تورش", "data", "pytorch", "باي تورش"),
    ("tensorflow", "TensorFlow models", "تنسرفلو", "data", "tensorflow", "تنسرفلو"),
    ("nlp", "Natural language processing", "معالجة اللغة", "data", "nlp,text,tokens", "لغة طبيعية"),
    ("llm-apps", "LLM application patterns", "تطبيقات النماذج اللغوية", "core", "llm,prompt,agent", "نموذج لغوي,وكيل"),
    ("rag", "Retrieval augmented generation", "التوليد المعزز بالاسترجاع", "core", "rag,retrieval,embeddings", "استرجاع,تضمين"),
    ("vector-db", "Vector databases", "قواعد المتجهات", "data", "vector database,faiss,pinecone", "متجهات"),
    ("mlops", "MLOps lifecycle", "دورة MLOps", "quality", "mlops,training pipeline", "أوتنة نماذج"),
    ("docker", "Docker containers", "حاويات دوكر", "build", "docker,container", "دوكر,حاوية"),
    ("kubernetes", "Kubernetes orchestration", "كوبرنيتس", "build", "kubernetes,k8s,pods", "كوبرنيتس"),
    ("ci-cd", "CI/CD pipelines", "خطوط التكامل المستمر", "build", "ci,cd,pipeline,actions", "تكامل مستمر,نشر"),
    ("github-actions", "GitHub Actions workflows", "إجراءات غيت هاب", "build", "github actions,workflow yaml", "إجراءات"),
    ("terraform", "Terraform infrastructure", "تيرافورم", "build", "terraform,iac", "تيرافورم"),
    ("aws", "AWS cloud services", "خدمات AWS", "build", "aws,lambda,s3", "أمازون"),
    ("gcp", "Google Cloud services", "خدمات Google Cloud", "build", "gcp,google cloud", "جوجل كلاود"),
    ("azure", "Azure cloud services", "خدمات Azure", "build", "azure", "أزور"),
    ("serverless", "Serverless architecture", "معمارية بلا خوادم", "build", "serverless,functions", "بلا خادم"),
    ("nginx", "NGINX configuration", "إعداد NGINX", "web", "nginx,reverse proxy", "إنجن إكس"),
    ("linux-cli", "Linux command line", "سطر أوامر لينكس", "build", "linux,bash,shell", "لينكس,طرفية"),
    ("bash-scripting", "Bash scripting", "سكربتات باش", "build", "bash,script", "باش"),
    ("powershell", "PowerShell scripting", "باور شل", "build", "powershell", "باور شل"),
    ("git", "Git version control", "غيت", "build", "git,branch,merge", "غيت,فرع"),
    ("gitflow", "Git branching strategy", "استراتيجية الفروع", "build", "gitflow,branching", "فروع"),
    ("code-review-practice", "Code review practice", "مراجعة الكود", "quality", "code review,pr feedback", "مراجعة"),
    ("refactoring-practice", "Refactoring practice", "إعادة الهيكلة", "quality", "refactor,clean code", "هيكلة"),
    ("clean-architecture", "Clean architecture", "المعمارية النظيفة", "core", "clean architecture,layers", "معمارية نظيفة"),
    ("solid-principles", "SOLID principles", "مبادئ SOLID", "quality", "solid,principles", "مبادئ"),
    ("design-patterns", "Design patterns", "أنماط التصميم", "quality", "design patterns,singleton,factory", "أنماط"),
    ("testing-units", "Unit testing", "اختبارات الوحدة", "quality", "unit test,mock", "اختبار وحدة"),
    ("testing-integration", "Integration testing", "اختبارات التكامل", "quality", "integration test,e2e", "اختبار تكامل"),
    ("tdd", "Test-driven development", "التطوير بالاختبار أولاً", "quality", "tdd,red green", "تطوير بالاختبار"),
    ("performance-profiling", "Performance profiling", "قياس الأداء", "quality", "profile,latency,bottleneck", "أداء,عنق زجاجة"),
    ("memory-optimization", "Memory optimization", "تحسين الذاكرة", "quality", "memory,leak,heap", "ذاكرة,تسريب"),
    ("security-basics", "Application security basics", "أساسيات الأمان", "quality", "security,owasp,vulnerability", "أمان,ثغرة"),
    ("auth-security", "Authentication and authorization", "المصادقة والتصريح", "quality", "auth,oauth,jwt,session", "مصادقة,تصريح"),
    ("crypto-basics", "Applied cryptography basics", "أساسيات التشفير", "quality", "encryption,aes,hash", "تشفير"),
    ("secrets-management", "Secrets management", "إدارة الأسرار", "quality", "secrets,api keys,vault", "أسرار,مفاتيح"),
    ("api-security", "API security hardening", "تحصين الواجهات", "quality", "api security,rate limit", "تحصين"),
    ("threat-modeling", "Threat modeling", "نمذجة التهديدات", "quality", "threat model,stride", "تهديدات"),
    ("pen-test-defense", "Defensive penetration testing", "اختبار اختراق دفاعي", "quality", "pentest,defensive,audit", "اختراق دفاعي"),
    ("ux-research", "UX research", "بحوث تجربة المستخدم", "design", "ux research,interviews", "تجربة مستخدم"),
    ("wireframing", "Wireframing", "النماذج الشبكية", "design", "wireframe,lo-fi", "نموذج شبكي"),
    ("prototyping-design", "Rapid prototyping", "نماذج سريعة", "design", "prototype,figma", "نموذج أولي"),
    ("design-systems-practice", "Design systems", "أنظمة التصميم", "design", "design system,tokens", "نظام تصميم"),
    ("typography", "Typography", "الطباعة والخطوط", "design", "typography,fonts,type scale", "خطوط,طباعة"),
    ("color-theory", "Color theory", "نظرية الألوان", "design", "color,palette,contrast", "ألوان,لوحة"),
    ("motion-design", "Motion and animation", "الحركة والتحريك", "design", "animation,motion,transition", "حركة,تحريك"),
    ("icon-design", "Icon design", "تصميم الأيقونات", "design", "icon,iconography", "أيقونات"),
    ("branding", "Branding and identity", "الهوية والعلامة", "design", "brand,identity,logo", "هوية,شعار"),
    ("arabic-typography", "Arabic typography", "الخطوط العربية", "design", "arabic font,rtl type", "خط عربي"),
    ("dark-ui", "Dark interface design", "واجهات داكنة", "design", "dark mode,dark theme", "وضع داكن"),
    ("gamification-design", "Gamification", "التلعيب", "design", "gamification,badges,points", "تلعيب"),
    ("product-strategy", "Product strategy", "استراتيجية المنتج", "core", "product strategy,roadmap", "منتج"),
    ("requirements-practice", "Requirements gathering", "جمع المتطلبات", "core", "requirements,scope,acceptance", "متطلبات"),
    ("user-stories", "User stories", "قصص المستخدم", "core", "user story,acceptance criteria", "قصص مستخدم"),
    ("agile", "Agile delivery", "أجايل", "core", "agile,scrum,kanban", "أجايل"),
    ("sprint-practice", "Sprint planning", "تخطيط السبرنت", "core", "sprint,planning", "سبرنت"),
    ("prioritization", "Prioritization frameworks", "ترتيب الأولويات", "core", "prioritize,moscow,impact", "أولويات"),
    ("estimation-practice", "Effort estimation", "تقدير الجهد", "core", "estimate,story points", "تقدير"),
    ("risk-management", "Risk management", "إدارة المخاطر", "core", "risk,mitigation", "مخاطر"),
    ("premortem-practice", "Pre-mortem analysis", "تحليل ما قبل الفشل", "core", "premortem,failure modes", "ما قبل الفشل"),
    ("decision-frameworks", "Decision frameworks", "أطر القرار", "core", "decision,trade-offs,pros cons", "قرار"),
    ("first-principles-practice", "First-principles thinking", "التفكير من المبادئ", "core", "first principles,assumptions", "مبادئ"),
    ("systems-thinking-practice", "Systems thinking", "التفكير المنظومي", "core", "systems thinking,feedback loop", "منظومي"),
    ("root-cause-practice", "Root cause analysis", "تحليل السبب الجذري", "quality", "root cause,5 whys,incident", "سبب جذري"),
    ("incident-response", "Incident response", "الاستجابة للحوادث", "quality", "incident,oncall,postmortem", "حوادث"),
    ("observability-practice", "Observability", "الرصد والقياس", "quality", "observability,logs,metrics,traces", "رصد"),
    ("monitoring-setup", "Monitoring and alerting", "المراقبة والتنبيه", "quality", "monitoring,alerting,uptime", "مراقبة"),
    ("devops-practice", "DevOps culture and practice", "ديف أوبس", "build", "devops,automation", "ديف أوبس"),
    ("deployment-practice", "Deployment runbooks", "دفاتر النشر", "build", "deploy,release,rollout", "نشر,إطلاق"),
    ("release-management", "Release management", "إدارة الإصدارات", "build", "release,versioning,changelog", "إصدار"),
    ("app-store-publish", "App store publishing", "النشر في المتاجر", "mobile", "play store,app store,publish", "متجر"),
    ("firebase", "Firebase integration", "فايربيس", "mobile", "firebase,firestore", "فايربيس"),
    ("push-notifications", "Push notifications", "الإشعارات", "mobile", "push,notification,fcm", "إشعارات"),
    ("offline-first", "Offline-first apps", "تطبيقات بلا اتصال", "mobile", "offline,sync", "بلا اتصال"),
    ("battery-efficiency", "Battery efficiency", "كفاءة البطارية", "mobile", "battery,background,doze", "بطارية"),
    ("android-security", "Android app security", "أمان أندرويد", "mobile", "android security,keystore", "أمان أندرويد"),
    ("jetpack-libraries", "Jetpack libraries", "مكتبات جيت باك", "mobile", "jetpack,room,workmanager", "جيت باك"),
    ("coroutines", "Coroutines and flows", "الكوروتينات", "mobile", "coroutine,flow,async", "كوروتين"),
    ("swiftui", "SwiftUI interfaces", "سويفت يو آي", "mobile", "swiftui", "سويفت يو آي"),
    ("flutter-state", "Flutter state management", "إدارة الحالة في فلاتر", "mobile", "flutter state,provider,bloc", "حالة فلاتر"),
    ("react-hooks", "React hooks", "خطافات ريأكت", "web", "hooks,usestate,useeffect", "خطافات"),
    ("state-management-web", "Web state management", "إدارة الحالة على الويب", "web", "state,redux,zustand", "حالة"),
    ("forms-validation", "Forms and validation", "النماذج والتحقق", "web", "form,validation", "نماذج,تحقق"),
    ("i18n", "Internationalization", "التدويل", "web", "i18n,l10n,translation", "تدويل,ترجمة"),
    ("rtl-design", "RTL interface design", "تصميم الواجهات العربية", "design", "rtl,arabic ui", "عربي,يمين يسار"),
    ("caching-strategies", "Caching strategies", "استراتيجيات التخزين المؤقت", "web", "cache,cdn,ttl", "تخزين مؤقت"),
    ("load-testing", "Load testing", "اختبار الحمل", "quality", "load test,stress,benchmark", "حمل"),
    ("api-documentation", "API documentation", "توثيق الواجهات", "writing", "api docs,openapi,swagger", "توثيق"),
    ("technical-writing", "Technical writing", "الكتابة التقنية", "writing", "documentation,writing", "كتابة تقنية"),
    ("readme-craft", "README craft", "كتابة ملف README", "writing", "readme", "توثيق مشروع"),
    ("blog-writing", "Blog writing", "كتابة المقالات", "writing", "blog,article", "مقال"),
    ("copywriting", "Copywriting", "كتابة المحتوى الإعلاني", "writing", "copy,landing page", "محتوى إعلاني"),
    ("storytelling", "Storytelling", "فن السرد", "writing", "story,narrative", "سرد,قصة"),
    ("presentation-craft", "Presentation design", "تصميم العروض", "writing", "slides,presentation,pitch", "عرض"),
    ("email-writing", "Professional email writing", "كتابة البريد المهني", "writing", "email,letter", "بريد"),
    ("resume-craft", "Resume writing", "كتابة السيرة الذاتية", "writing", "resume,cv", "سيرة ذاتية"),
    ("teaching-practice", "Teaching and lesson design", "التصميم التعليمي", "writing", "teach,lesson,curriculum", "تعليم,درس"),
    ("learning-path-design", "Learning path design", "تصميم مسارات التعلم", "writing", "learning path,roadmap", "مسار تعلم"),
    ("interview-prep", "Interview preparation", "التحضير للمقابلات", "writing", "interview,questions", "مقابلة"),
    ("exploration-method", "Exploration and discovery method", "منهجية الاستكشاف", "core", "explore,discover,survey", "استكشاف"),
    ("web-research", "Web research method", "البحث عبر الويب", "core", "research,web search,sources", "بحث"),
    ("competitive-analysis-practice", "Competitive analysis", "تحليل المنافسين", "core", "competitor,market,comparison", "منافسون"),
    ("market-sizing-practice", "Market sizing", "تقدير حجم السوق", "core", "market size,tam,sam", "حجم سوق"),
    ("business-model", "Business model design", "تصميم نموذج العمل", "core", "business model,pricing", "نموذج عمل"),
    ("finance-basics", "Financial analysis basics", "أساسيات التحليل المالي", "data", "finance,valuation,cash flow", "مالي"),
    ("accounting-basics", "Accounting basics", "أساسيات المحاسبة", "data", "accounting,bookkeeping", "محاسبة"),
    ("project-management", "Project management", "إدارة المشاريع", "core", "project,plan,milestone", "مشروع"),
    ("time-management", "Time management", "إدارة الوقت", "core", "time,productivity,focus", "وقت"),
    ("automation-practice", "Workflow automation", "أتمتة سير العمل", "build", "automate,workflow,script", "أتمتة"),
    ("no-code", "No-code building", "البناء بدون كود", "build", "no code,low code", "بدون كود"),
    ("browser-extension", "Browser extension development", "إضافات المتصفح", "web", "extension,chrome addon", "إضافة متصفح"),
    ("game-design", "Game design", "تصميم الألعاب", "build", "game,loop,level design", "لعبة"),
    ("game-physics", "Game physics", "فيزياء الألعاب", "build", "physics,collision", "فيزياء"),
    ("pixel-art", "Pixel art", "فن البكسل", "design", "pixel art,sprite", "بكسل"),
    ("shader-programming", "Shader programming", "برمجة الشيدرز", "design", "shader,glsl,fragment", "شيدر"),
    ("image-processing", "Image processing", "معالجة الصور", "data", "image,filter,opencv", "صور"),
    ("video-editing-automation", "Video editing automation", "أتمتة مونتاج الفيديو", "build", "video,ffmpeg,edit", "فيديو,مونتاج"),
    ("audio-processing", "Audio processing", "معالجة الصوت", "data", "audio,ffmpeg,pcm", "صوت"),
    ("speech-tech", "Speech recognition and TTS", "التعرف على الكلام", "data", "speech,tts,stt", "كلام"),
    ("computer-vision", "Computer vision", "رؤية الحاسوب", "data", "vision,ocr,detect", "رؤية"),
    ("gen-image", "Generative image workflows", "توليد الصور", "design", "generate image,ai art", "توليد صور"),
    ("gen-video", "Generative video workflows", "توليد الفيديو", "design", "generate video,ai video", "توليد فيديو"),
    ("prompt-engineering-practice", "Prompt engineering", "هندسة البرومبت", "core", "prompt,patterns", "برومبت"),
    ("ai-agents-patterns", "AI agent patterns", "أنماط وكلاء الذكاء", "core", "agent,tool calling,planner", "وكلاء"),
    ("mcp-integration", "MCP integration", "تكامل MCP", "core", "mcp,model context protocol", "بروتوكول"),
    ("tool-calling", "Tool calling patterns", "أنماط استدعاء الأدوات", "core", "tool calling,function call", "استدعاء أدوات"),
    ("gdrive-automation", "Google Drive automation", "أتمتة Google Drive", "gworkspace", "drive,google drive,files", "درايف,ملفات جوجل"),
    ("gmail-automation", "Gmail automation", "أتمتة Gmail", "gworkspace", "gmail,email,inbox", "جيميل,بريد"),
    ("gcal-automation", "Google Calendar automation", "أتمتة التقويم", "gworkspace", "calendar,events,schedule", "تقويم,مواعيد"),
    ("gaccount-linking", "Google account linking", "ربط حسابات Google", "gworkspace", "connect google,account linking,oauth", "ربط حساب,جوجل"),
    ("gworkspace-flows", "Google Workspace workflows", "سيناريوهات Google Workspace", "gworkspace", "workspace,automation flow", "مساحة عمل"),
]

# (variant slug, en sentence, ar sentence, extra keywords)
VARIANTS = [
    ("fundamentals", "fundamentals playbook: core concepts, terminology and one small working example.", "دليل الأساسيات: المفاهيم الجوهرية والمصطلحات ومثال عملي صغير.", "basics,intro"),
    ("checklist", "step-by-step checklist with a verification point after every step.", "قائمة خطوات متسلسلة مع نقطة تحقق بعد كل خطوة.", "checklist,steps"),
    ("best-practices", "best-practices guide: conventions, common pitfalls and recommended defaults.", "دليل أفضل الممارسات: الاتفاقيات والأخطاء الشائعة والإعدادات الموصى بها.", "best practices"),
    ("review", "review checklist: what to inspect before declaring the work done.", "قائمة مراجعة: ما يجب فحصه قبل إعلان اكتمال العمل.", "review,audit"),
    ("troubleshooting", "troubleshooting guide: common failure modes and how to isolate each one.", "دليل حل المشكلات: الأعطال الشائعة وطريقة عزل كل منها.", "debug,fail,خطأ,عطل"),
    ("quickref", "quick reference of the commands, APIs and settings used most.", "مرجع سريع لأكثر الأوامر والواجهات والإعدادات استخداماً.", "cheatsheet,reference"),
    ("beginner-path", "beginner path: what to learn first, in order, with small practice tasks.", "مسار المبتدئين: ما تتعلمه أولاً بالترتيب مع تمارين صغيرة.", "beginner,learn,تعلم"),
    ("advanced", "advanced patterns: expert techniques and when each one pays off.", "أنماط متقدمة: تقنيات الخبراء ومتى يستحق كل منها الاستخدام.", "advanced,expert"),
    ("security-check", "security checklist: risks, hardening steps and safe defaults.", "قائمة أمنية: المخاطر وخطوات التحصين والإعدادات الآمنة.", "security,hardening"),
    ("performance", "performance guide: how to measure, find the bottleneck and improve.", "دليل الأداء: القياس وإيجاد عنق الزجاجة ثم التحسين.", "speed,fast,سرعة"),
    ("testing", "testing strategy: what to test, at which layer and how often.", "استراتيجية الاختبار: ماذا تختبر وفي أي طبقة وبأي معدل.", "test,اختبار"),
    ("automation", "automation playbook: repetitive steps worth scripting and how to verify them.", "دليل الأتمتة: الخطوات المتكررة التي تُبرمج وكيف تتحقق منها.", "automate,script"),
    ("design-guide", "design guidelines: layout, spacing and visual hierarchy rules.", "إرشادات التصميم: قواعد التخطيط والتباعد والتسلسل البصري.", "design,visual"),
    ("migration", "migration guide: moving from older versions safely, step by step.", "دليل الترحيل: الانتقال من الإصدارات الأقدم بأمان خطوة بخطوة.", "migrate,upgrade"),
    ("teaching", "teaching plan: a lesson outline with examples and exercises for learners.", "خطة تدريس: مخطط درس بأمثلة وتمارين للمتعلمين.", "teach,lesson,درس"),
    ("architecture", "architecture notes: components, boundaries and trade-offs.", "ملاحظات معمارية: المكونات والحدود والمقايضات.", "architecture"),
    ("code-review", "code-review checklist: what to look for and how to phrase feedback.", "قائمة مراجعة الكود: ما تبحث عنه وكيف صياغة الملاحظات.", "code review"),
    ("deployment", "deployment runbook: ship, verify, monitor and roll back if needed.", "دفتر النشر: الإطلاق والتحقق والمراقبة والتراجع عند الحاجة.", "deploy,rollout"),
    ("debugging", "debugging drills: reproduce, isolate, fix, then add a regression test.", "تمارين التنقيح: إعادة الإنتاج ثم العزل ثم الإصلاح ثم اختبار انحدار.", "debug,isolat"),
    ("cleanup", "clean-up checklist: naming, dead code, duplication and docs.", "قائمة تنظيف: التسمية والكود الميت والتكرار والتوثيق.", "cleanup,dedup"),
    ("requirements", "requirements template: scope, acceptance criteria and edge cases.", "قالب متطلبات: النطاق ومعايير القبول والحالات الحدية.", "requirements,scope"),
    ("planning", "planning template: milestones, estimates, owners and risks.", "قالب تخطيط: المراحل والتقديرات والمسؤوليات والمخاطر.", "plan,milestone"),
    ("analysis", "analysis worksheet: data to collect, questions to answer, output format.", "ورقة تحليل: البيانات المطلوبة والأسئلة وصيغة المخرج.", "analysis,تقرير"),
    ("exploration", "exploration map: the sources and tools to survey before deciding.", "خريطة استكشاف: المصادر والأدوات التي تُسحب قبل القرار.", "explore,survey"),
    ("interview", "interview prep: the concepts and exercises that prove real understanding.", "تحضير المقابلات: المفاهيم والتمارين التي تثبت الفهم الحقيقي.", "interview"),
    ("patterns", "pattern catalog: recurring solutions and their trade-offs.", "كتالوج الأنماط: الحلول المتكررة ومقايضاتها.", "patterns"),
    ("errors", "error catalog: the frequent messages, their causes and their fixes.", "كتالوج الأخطاء: الرسائل الشائعة وأسبابها وإصلاحها.", "error,fix,إصلاح"),
    ("workflow", "end-to-end workflow: from a blank folder to a verified result.", "سيناريو كامل: من مجلد فارغ إلى نتيجة مُتحقق منها.", "workflow,e2e"),
    ("optimization", "optimization passes: cheap wins first, structural wins second.", "تمريرات التحسين: المكاسب الرخيصة أولاً ثم الهيكلية.", "optimize,improve"),
    ("glossary", "glossary: the terms of the field with one-line definitions.", "مسرد مصطلحات: مصطلحات المجال بتعريفات سطرية.", "glossary,terms"),
    ("case-studies", "case studies: three real scenarios with what worked and what failed.", "دراسات حالة: ثلاثة سيناريوهات واقعية وما نجح وما فشل.", "case study"),
    ("daily-practice", "daily practice plan: short drills that build the skill in 30 minutes a day.", "خطة تدريب يومية: تمارين قصيرة تبني المهارة في 30 دقيقة يومياً.", "practice,drill"),
    ("team-playbook", "team playbook: roles, hand-offs and review gates for group work.", "دفتر الفريق: الأدوار والتسليم وبوابات المراجعة للعمل الجماعي.", "team,roles"),
    ("tooling", "tooling guide: the tools that speed this work up and when to use each.", "دليل الأدوات: الأدوات التي تسرّع العمل ومتى تستخدم كل منها.", "tools"),
    ("compliance", "compliance notes: rules, licenses and privacy duties to respect.", "ملاحظات الامتثال: القواعد والتراخيص وواجبات الخصوصية.", "compliance,privacy"),
    ("accessibility", "accessibility pass: making the result usable by everyone.", "تمرير الوصول: جعل النتيجة قابلة للاستخدام للجميع.", "accessibility,a11y"),
    ("localization", "localization pass: languages, formats and direction handling.", "تمرير التوطين: اللغات والصيغ ومعالجة الاتجاه.", "i18n,arabic,rtl"),
    ("benchmark", "benchmark protocol: fair comparisons and how to report numbers.", "بروتوكول القياس: مقارنات عادلة وكيفية تقرير الأرقام.", "benchmark,measure"),
    ("portfolio", "portfolio angle: how to present this work to an employer or client.", "زاوية المعرض: كيف تعرض هذا العمل لصاحب عمل أو عميل.", "portfolio"),
    ("next-steps", "next steps: what to learn and build right after this topic.", "الخطوات التالية: ما تتعلمه وتبنيه مباشرة بعد هذا الموضوع.", "next,roadmap"),
    ("pitfalls", "pitfall list: the mistakes practitioners make most and how to avoid them.", "قائمة الفخاخ: أشهر أخطاء الممارسين وكيف تتجنبها.", "pitfalls,mistakes"),
    ("toolchain", "environment setup: installing, configuring and verifying the toolchain.", "إعداد البيئة: تثبيت وضبط والتحقق من أدوات العمل.", "setup,install"),
    ("style", "style guide: naming, formatting and structure conventions.", "دليل الأسلوب: اتفاقيات التسمية والتنسيق والبنية.", "style,format"),
    ("scale", "scaling notes: what changes when usage grows tenfold.", "ملاحظات التوسع: ما يتغير عند نمو الاستخدام عشرة أضعاف.", "scale,growth"),
    ("data-flow", "data-flow walkthrough: where inputs come from and where outputs go.", "جولة في تدفق البيانات: من أين تأتي المدخلات وأين تذهب المخرجات.", "data flow"),
    ("mini-project", "mini-project brief: a one-day build that exercises this topic end to end.", "موجز مشروع صغير: بناء ليوم كامل يمارس هذا الموضوع بالكامل.", "project,مشروع"),
    ("faq", "FAQ: the questions people actually ask, with short answers.", "أسئلة شائعة: الأسئلة الحقيقية بإجابات موجزة.", "faq,questions"),
]

BAN = re.compile(r"[|\n\r]")
AR_NUM = "0123456789"


def slugify(s):
    return re.sub(r"[^a-z0-9]+", "-", s).strip("-")


rows = []
seen = set()
for tslug, ten, tar, cat, tkw_en, tkw_ar in TOPICS:
    for i, (vslug, ven, var, vkw) in enumerate(VARIANTS, 1):
        sid = f"gx-{tslug}-{vslug}"
        assert sid not in seen, sid
        seen.add(sid)
        assert not BAN.search(ten + tar + ven + var)
        desc = f"{ten} {ven} ({tar})"
        kws = ",".join(filter(None, [tkw_en, vkw, tkw_ar]))
        rows.append(f"{sid}|{cat}|{desc}|{kws}|")

# Custom ordering: group by topic keeps file readable; category derived per topic.
# Java limits a single method to 64KB of bytecode; chunk the array initializer.
CHUNK = 400
chunks = [rows[i:i + CHUNK] for i in range(0, len(rows), CHUNK)]

fields = "\n".join(
    f"    private static final class C{ci} {{ static final String[] ROWS = {{\n"
    + ",\n".join(f'            "{r}"' for r in chunk)
    + ",\n    }; }\n"
    for ci, chunk in enumerate(chunks)
)
concat = "\n".join(
    f"        for (String r : C{ci}.ROWS) out.add(r);" for ci in range(len(chunks))
)
java = (
    'package com.heroes.gpt;\n\n'
    'import java.util.ArrayList;\n'
    'import java.util.List;\n\n'
    '/**\n'
    ' * v40 — generated guidance-playbook rows for {@link SkillCatalog}.\n'
    ' *\n'
    ' * One row per generated skill, in SkillCatalog\'s format\n'
    ' * {@code id|category|description|keywords|tool}. These are honest text\n'
    ' * playbooks: none of them claims to execute anything. ' + str(len(rows)) + ' rows across\n'
    ' * ' + str(len(TOPICS)) + ' topics and ' + str(len(VARIANTS)) + ' variants. Split into '
    + str(len(chunks)) + ' arrays because Java\n'
    ' * caps a single initializer\'s bytecode at 64KB.\n'
    ' */\n'
    'final class SkillCatalogExtra {\n'
    '    private SkillCatalogExtra() {}\n\n'
    + fields +
    '\n    /** Every generated row, in generation order. */\n'
    '    static String[] all() {\n'
    '        List<String> out = new ArrayList<>(' + str(len(rows)) + ');\n'
    + concat +
    '\n        return out.toArray(new String[0]);\n'
    '    }\n'
    '}\n'
)
with open("app/src/main/java/com/heroes/gpt/SkillCatalogExtra.java", "w", encoding="utf-8") as f:
    f.write(java)
print(f"rows={len(rows)} topics={len(TOPICS)} variants={len(VARIANTS)}")
cats = {}
for r in rows:
    c = r.split("|")[1]
    cats[c] = cats.get(c, 0) + 1
print(cats)
