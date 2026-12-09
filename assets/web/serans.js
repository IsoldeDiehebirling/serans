(() => {
  "use strict";

  const $ = id => document.getElementById(id);
  const pageTitles = { privacy: ["小窗", "Window"], analysis: ["分析", "Analysis"], appearance: ["外观", "Appearance"], settings: ["设置", "Settings"], account: ["账号", "Account"], history: ["记录", "History"], ask: ["新对话", "New chat"], backends: ["小窗后端", "Window backend"] };
  const pages = Object.keys(pageTitles);
  const settingsPages = new Set(["analysis", "appearance", "account", "backends"]);
  const backendOptions = [...document.querySelectorAll('input[name="strictPrivacyBackend"]')];
  const filterButtons = [...document.querySelectorAll("[data-history-filter]")];
  const settings = [...document.querySelectorAll("[data-setting]")];
  const swatches = [...document.querySelectorAll("[data-color]")];
  const localized = [...document.querySelectorAll("[data-en], [data-en-label], [data-en-placeholder]")].map(node => ({
    node, text: node.hasAttribute("data-en") ? node.textContent : null,
    label: node.getAttribute("aria-label"),
    placeholder: node.getAttribute("placeholder"),
  }));
  const bridge = window.SeransBridge;
  let state = { theme: "night", textZoom: 100, stats: {}, settings: {} };
  let style = { color: 0, opacity: 100, roundCorners: true, edgeHighlight: true };
  let model = {};
  let page = "ask";
  let analysisBackTarget = "settings";
  let language = "zh-CN";
  let toastTimer;
  let pageAnimation;
  let pendingAnalysis;
  let pendingWindow;
  let windowSnapshot;
  let nextDrawerPage;
  let historyItem;
  let historyEntries = [];
  let historyFilter = "all";
  let historyHasMore = false;
  let historyError = "";
  let recentHistoryId;
  let historySearchTimer;
  let tokenUsage = {};
  let ask;
  let askTimer;
  let mediaRun;
  let priorTextTurn;
  let mode = "text";
  let access = "workspace";
  let accessChanging = false;
  let detailUsage = {};
  let models = {};
  let searchResults = {};
  let settingsHub;
  const modeTitles = {
    text: ["文字对话", "Text chat"],
    image: ["识图模式", "Screen analysis"],
    audio: ["听音搜索模式", "Audio search"],
    subtitle: ["字幕模式", "Live captions"],
  };
  const accessTitles = {
    none: ["不可查看", "Web only"],
    workspace: ["工作区内查看", "Workspace access"],
    full: ["完全权限", "Full granted access"],
    review: ["自动审查", "Automatic review"],
  };
  const privacyBackendNames = {
    wireless: ["内置无线调试", "Built-in wireless debugging"],
    root: ["Root", "Root"],
    shizuku: ["Shizuku", "Shizuku"],
  };
  const privacyBackendStates = {
    unpaired: ["未配对", "Unpaired", "idle"],
    paired: ["已配对，待连接", "Paired, awaiting connection", "pending"],
    connecting: ["正在连接", "Connecting", "pending"],
    connected: ["已连接", "Connected", "active"],
    expired: ["已失效", "Expired", "error"],
    debuggingOff: ["无线调试未开启", "Wireless debugging is off", "error"],
    suMissing: ["未检测到 su", "su was not detected", "error"],
    rootAvailable: ["已检测到 su，待验证授权", "su detected, grant unverified", "idle"],
    rootDenied: ["Root 未授权", "Root access denied", "error"],
    shizukuStopped: ["Shizuku 未运行", "Shizuku is stopped", "error"],
    shizukuPermission: ["Shizuku 待授权", "Shizuku permission required", "pending"],
    error: ["状态检查失败", "Status check failed", "error"],
  };
  const screenRootStates = {
    unknown: ["未检测", "Unchecked", "idle"],
    checking: ["检测中", "Checking", "pending"],
    authorized: ["已授权", "Authorized", "active"],
    denied: ["未授权", "No grant", "error"],
    missing: ["未检测到 Root", "Root unavailable", "error"],
    error: ["检测失败", "Check failed", "error"],
  };
  const audioCapabilityStates = {
    available: ["可用", "Available", "active"],
    degraded: ["受限", "Limited", "pending"],
    unavailable: ["不可用", "Unavailable", "error"],
    unchecked: ["未检测", "Unchecked", "idle"],
    checking: ["检测中", "Checking", "pending"],
  };
  const audioCapabilityHints = {
    available: ["上次听音取得了播放音频。其他应用可能限制采集。", "The last audio search captured playback. Other apps may restrict capture."],
    unchecked: ["首次听音会在本机检测当前播放音频。", "The first audio search checks current playback on this device."],
    checking: ["正在本机检测能否采集播放音频。", "Checking on this device whether playback can be captured."],
    access: ["当前对话只允许联网搜索。请先切换对话权限。", "This conversation allows web search only. Change its access settings to capture audio."],
    model: ["请选用支持音频输入的模型。", "Select a model that accepts audio input."],
    projection: ["请先开启 Android 屏幕共享。", "Start Android screen sharing first."],
    permission: ["请允许 Android 的麦克风权限，用于采集播放音频。", "Grant Android microphone permission to capture playback audio."],
    no_signal: ["未取得可用的播放音频。请确认有声音正在播放。部分应用会限制采集。", "No usable playback audio was captured. Check that audio is playing. Some apps restrict capture."],
    recorder: ["无法启动或读取播放音频。请重试听音。", "Playback audio could not be recorded or read. Try audio search again."],
  };
  const privacyBackendFailures = {
    PAIR_REQUIRED: ["当前无线调试配对不可用。请获取新的六位配对码后重试。", "Wireless pairing is unavailable. Get a fresh six-digit code and try again."],
    DEBUGGING_OFF: ["请在系统开发者选项中开启无线调试，再检查或重新配对。", "Enable wireless debugging in Android developer options, then refresh or pair again."],
    ROOT_MISSING: ["这台手机未检测到 su。可以改用内置无线调试或 Shizuku。", "su was not detected. Built-in wireless debugging and Shizuku are available as alternatives."],
    ROOT_DENIED: ["严格小窗会话未启动。请在 Root 管理器中为 serans-ate 授权。", "The strict window session did not start. Grant serans-ate access in your root manager."],
    SHIZUKU_STOPPED: ["请启动官方 Shizuku 的服务，返回这里再试。", "Start the official Shizuku service and try again here."],
    SHIZUKU_PERMISSION: ["请再次打开小窗，并在 Shizuku 的授权提示中允许 serans-ate。", "Open the window again and grant serans-ate access when Shizuku prompts."],
    UNREACHABLE: ["无法连接当前后端。检查连接状态后重试，或换一个后端。", "Could not reach this backend. Check its connection and try again, or choose another backend."],
    TIMEOUT: ["启动严格小窗超时。检查当前后端状态后重试，或换一个后端。", "Starting the strict window timed out. Check the backend and try again, or choose another backend."],
    START_REJECTED: ["当前后端未能启动严格小窗会话。请刷新状态后重试，或换一个后端。", "This backend could not start the strict window session. Refresh its status and try again, or choose another backend."],
  };
  const pageScroll = new Map();

  const t = (zh, en) => language === "en" ? en : zh;
  const press = (node, value) => node.setAttribute("aria-pressed", String(value));
  const check = (node, value) => node.setAttribute("aria-checked", String(Boolean(value)));

  function text(id, value) {
    const node = $(id);
    const next = String(value);
    if (node.textContent !== next) node.textContent = next;
  }

  function call(method, ...args) {
    try { return bridge?.[method]?.(...args); }
    catch { return undefined; }
  }

  function read(method, ...args) {
    try {
      const value = JSON.parse(call(method, ...args));
      return value && typeof value === "object" ? value : {};
    } catch { return {}; }
  }

  function notify(message) {
    clearTimeout(toastTimer);
    text("toast", message);
    $("toast").hidden = false;
    toastTimer = setTimeout(() => { $("toast").hidden = true; }, 2800);
  }

  function nativeAction() {
    if (bridge) return true;
    notify(t("请在 serans-ate Android 应用中使用此功能。", "Use this feature in the serans-ate Android app."));
    return false;
  }

  function chip(id, message, status = "idle") {
    text(id, message);
    $(id).dataset.state = status;
  }

  function showMessage(id, message) {
    text(id, message || "");
    $(id).hidden = !message;
  }

  function renderStyle() {
    const preview = $("appearanceToggle");
    preview.dataset.colorIndex = String(style.color);
    preview.dataset.corners = String(style.roundCorners);
    preview.dataset.highlight = String(style.edgeHighlight);
    preview.style.setProperty("--preview-opacity", style.opacity / 100);
    $("opacityRange").value = String(style.opacity);
    text("opacityValue", style.opacity + "%");
    swatches.forEach(button => press(button, Number(button.dataset.color) === style.color));
  }

  function renderPreferences() {
    document.body.dataset.theme = state.theme;
    document.documentElement.toggleAttribute("data-reduce-motion", Boolean(state.reduceMotion));
    press($("themeDay"), state.theme === "day");
    press($("themeNight"), state.theme === "night");
    $("themeQuickIcon").setAttribute("href", state.theme === "night" ? "#i-sun" : "#i-moon");
    $("zoomSlider").value = String(state.textZoom);
    text("zoomValue", state.textZoom + "%");
    if (!bridge) document.documentElement.style.fontSize = state.textZoom + "%";
    settings.forEach(button => {
      const key = button.dataset.setting;
      check(button, key in style ? style[key] : state.settings[key]);
    });
  }

  function updateModelSummary() {
    text("modelSummary", model.model || t("尚未设置模型", "No model configured"));
    if ($("homeModelLabel")) text("homeModelLabel", model.model || t("选择模型", "Choose model"));
  }

  function count(value) {
    return Number.isFinite(value) ? value.toLocaleString(language) : "—";
  }

  function modelHost() {
    try { return new URL(model.endpoint).hostname; }
    catch { return ""; }
  }

  function renderAccount() {
    const keyLabel = model.hasKey ? t("已保存密钥", "Key saved") : t("未设置密钥", "No key saved");
    const provider = modelHost();
    text("accountState", provider ? [keyLabel, provider].join("\n") : keyLabel);
    text("accountProvider", [provider, model.model].filter(Boolean).join(" · ") ||
      t("填写服务地址、模型与密钥", "Set the endpoint, model, and key"));
    chip("accountKeyChip", keyLabel, model.hasKey ? "active" : "idle");
    text("accountTokenTotal", count(tokenUsage.totalTokens));
    text("tokenTotal", count(tokenUsage.totalTokens));
    text("tokenInput", count(tokenUsage.inputTokens));
    text("tokenOutput", count(tokenUsage.outputTokens));
    const recorded = tokenUsage.reportedRequests || 0;
    const total = tokenUsage.requestCount || 0;
    const hint = recorded ? t(
      "本机 " + count(recorded) + " / " + count(total) + " 次成功请求有用量。各项仅汇总服务实际返回的数字。",
      count(recorded) + " / " + count(total) + " successful local requests reported usage. Each total includes reported values only."
    ) : total ? t("服务未返回 Token 用量。", "The service did not report token usage.") :
      t("完成成功请求后，这里会显示服务返回的用量。", "Usage reported by the service will appear here after a successful request.");
    text("tokenStatus", tokenUsage.error || hint);

    const balance = state.accountBalance || {};
    $("accountBalancePanel").hidden = !model.balanceSupported || !model.hasKey;
    $("refreshAccountBalance").disabled = Boolean(balance.loading);
    const money = Array.isArray(balance.balances) ? balance.balances.map(item =>
      (item.currency === "CNY" ? "¥" : "US$") + item.amount).join(" · ") : "";
    showMessage("accountBalanceValue", money);
    const balanceHint = balance.loading ? t("正在查询…", "Checking balance…") :
      balance.error || (balance.checkedAt ? [
        balance.available ? "" : t("余额当前无法用于 API 调用。", "The balance is currently unavailable for API calls."),
        new Date(balance.checkedAt).toLocaleString(language),
      ].filter(Boolean).join(" · ") :
        t("查询当前密钥的官方账户余额。", "Check the official balance for this key."));
    text("accountBalanceStatus", balanceHint);
  }

  function describeSource(source) {
    if (source === "window-audio") return t("小窗听音", "Window audio");
    if (source === "window-image") return t("小窗识图", "Window image");
    if (source === "question") return t("文字问答", "Text Q&A");
    return t("屏幕分析", "Screen analysis");
  }

  function renderHistoryList() {
    const container = $("historyGroups");
    container.replaceChildren();
    const labels = {
      today: t("今天", "Today"), yesterday: t("昨天", "Yesterday"),
      week: t("本周", "This week"), earlier: t("更早", "Earlier"),
    };
    const blocks = window.SeransHistoryGroups.blocks(historyEntries, { filter: historyFilter });
    for (const { bucket, items } of blocks) {
      if (!items.length) continue;
      const section = document.createElement("section");
      const list = document.createElement("div");
      section.className = "history-group";
      list.className = "history-list";
      if (bucket) {
        const heading = document.createElement("h3");
        heading.textContent = labels[bucket];
        section.append(heading);
      }
      for (const item of items) {
        const button = document.createElement("button");
        const title = document.createElement("span");
        button.type = "button";
        button.className = "history-row";
        button.dataset.historyId = item.id;
        if (historyItem?.id === item.id && page === "history") button.setAttribute("aria-current", "true");
        title.className = "history-row-title";
        title.textContent = item.question || item.preview || describeSource(item.source);
        button.append(title);
        list.append(button);
      }
      section.append(list);
      container.append(section);
    }
    const noMatches = $("historySearch").value.trim() || historyFilter !== "all";
    text("historyEmpty", historyError || (noMatches ? t("没有匹配的记录", "No matching records") :
      t("已完成的回答会出现在这里。", "Completed answers will appear here.")));
    $("historyEmpty").hidden = historyEntries.length > 0;
    $("historyMore").hidden = !historyHasMore;
  }

  function loadHistory(append = false) {
    const query = $("historySearch").value.trim();
    const offset = append ? historyEntries.length : 0;
    const result = historyFilter === "all" ? read("getHistory", query, offset, 40) :
      read("getHistoryFiltered", query, offset, 40, historyFilter);
    const entries = Array.isArray(result.items) ? result.items : [];
    historyEntries = append ? historyEntries.concat(entries) : entries;
    historyHasMore = Boolean(result.hasMore);
    historyError = result.error || "";
    if (!append && !query && historyFilter === "all") {
      recentHistoryId = entries[0]?.id;
      $("drawerRecent").hidden = !recentHistoryId;
    }
    renderHistoryList();
    if (!append) $("drawerHistory").scrollTop = 0;
  }

  function renderHistoryItem() {
    if (!historyItem) return;
    const time = new Date(historyItem.createdAt).toLocaleString(language);
    text("historyMeta", [time, describeSource(historyItem.source), historyItem.model].filter(Boolean).join(" · "));
    text("historyQuestion", historyItem.question || describeSource(historyItem.source));
    text("historyAnswer", historyItem.answer || "");
    const total = historyItem.usage?.totalTokens;
    showMessage("historyTokens", Number.isFinite(total) ? count(total) + " Token" : "");
  }

  function renderAsk() {
    if (mediaRun && state.analysisIsText === false && state.analysisRevision !== mediaRun.revision) {
      ask = { ...mediaRun, answer: state.analysisResult, failed: Boolean(state.analysisFailed),
        completedRevision: state.analysisRevision };
      mediaRun = null;
    }
    if (mediaRun && /已取消本次访问|模型拒绝了本次访问/.test(state.status || "")) mediaRun = null;
    if (ask?.pending && state.analysisIsText !== false && state.analysisRevision !== ask.revision) {
      ask.pending = false;
      ask.failed = Boolean(state.analysisFailed);
      ask.answer = state.analysisResult;
      ask.completedRevision = state.analysisRevision;
      if (!ask.failed && !ask.media && ask.answer) {
        priorTextTurn = { question: ask.question, answer: ask.answer };
      }
      clearTimeout(askTimer);
    }
    const live = state.analysisPending && state.analysisPartial;
    const mediaStreaming = live && state.analysisIsText === false && mediaRun && mediaRun.revision === state.analysisRevision;
    const textStreaming = live && state.analysisIsText === true && ask?.pending
      && ask.revision === state.analysisRevision;
    const visibleAsk = mediaStreaming ? mediaRun : ask;
    const visibleAnswer = mediaStreaming || textStreaming ? state.analysisResult : ask?.answer;
    const captions = mode === "subtitle" && (state.subtitleActive || state.captionPreview);
    if ($("homeStarter")) $("homeStarter").hidden = Boolean(visibleAsk || captions);
    if ($("homeCaptions")) {
      $("homeCaptions").hidden = !captions;
      text("homeCaptionText", captions ? state.captionPreview || t("正在等待可识别的声音…", "Waiting for audio…") : "");
    }
    $("askQuestionBlock").hidden = !visibleAsk;
    text("askQuestionText", visibleAsk?.question || "");
    $("askAnswerBlock").hidden = !visibleAnswer || Boolean(visibleAsk?.failed);
    const liveAnswer = Boolean(mediaStreaming || textStreaming);
    if (liveAnswer) $("askAnswerBlock").setAttribute("aria-busy", "true");
    text("askAnswerText", visibleAnswer || "");
    if (!liveAnswer) $("askAnswerBlock").setAttribute("aria-busy", "false");
    if ($("mediaSearch")) {
      $("mediaSearch").hidden = mediaStreaming ||
        !(ask?.media === "audio" && ask.answer && !ask.failed && state.webSearch !== false);
    }
    const webOnly = access === "none";
    const busy = Boolean(ask?.pending || state.analysisPending || state.reviewingAccess || accessChanging);
    $("askInput").disabled = busy || (!webOnly && mode === "subtitle");
    $("askSend").disabled = busy || (!webOnly && state.subtitleActive && mode !== "subtitle");
    const mediaStatus = mode !== "text" && !webOnly ? state.status : "";
    const message = live && (mediaStreaming || textStreaming) ? t("正在接收回答…", "Receiving the reply…") :
      ask?.pending ? t("正在生成回答…", "Waiting for a reply…") : ask?.failed ? ask.answer :
      state.subtitleActive ? (state.windowOpen ? t("实时字幕正在小窗显示。", "Live captions appear in the floating window.") :
        t("实时字幕正在此页显示。", "Live captions appear on this page.")) :
      state.analysisPending ? t("请等待当前分析完成。", "Wait for the current analysis to finish.") : mediaStatus;
    showMessage("askStatus", message);
    $("askRetry").hidden = busy || webOnly || !ask?.failed || !state.analysisRetryable
      || ask.completedRevision !== state.analysisRevision;
    if ($("homeModeLabel")) text("homeModeLabel", t(...modeTitles[mode]));
    if ($("homeAccessLabel")) text("homeAccessLabel", t(...accessTitles[access]));
    if ($("homeRunMode")) {
      $("homeRunMode").hidden = mode === "text" || webOnly;
      $("homeRunMode").disabled = busy;
      text("homeRunMode", state.subtitleActive && mode === "subtitle" ? t("停止字幕", "Stop captions") :
        needsScreenSharing(mode) ? t("去屏幕共享设置", "Go to screen sharing settings") : t(...modeTitles[mode]));
    }
    document.querySelectorAll("[data-access]").forEach(button => press(button, button.dataset.access === access));
    document.querySelectorAll("[data-mode]").forEach(button => press(button, button.dataset.mode === mode));
  }

  function currentPrivacyBackend() {
    const snapshot = state.privacyBackends || {};
    return Object.hasOwn(privacyBackendNames, snapshot.selected) ? snapshot.selected : "wireless";
  }

  function privacyBackendStatus(snapshot, kind) {
    const status = snapshot.statuses?.[kind];
    const [zh, en, tone] = Object.hasOwn(privacyBackendStates, status) ? privacyBackendStates[status] : ["未检查", "Unchecked", "idle"];
    return { label: t(zh, en), tone };
  }

  function renderPrivacyBackends() {
    const snapshot = state.privacyBackends || {};
    const selected = currentPrivacyBackend();
    const wireless = selected === "wireless";
    const root = selected === "root";
    const shizuku = selected === "shizuku";
    const selectedStatus = snapshot.statuses?.[selected];
    const rePair = wireless && (["expired", "paired", "connected", "error"].includes(selectedStatus) ||
      ["PAIR_REQUIRED", "UNREACHABLE", "TIMEOUT", "START_REJECTED"].includes(snapshot.failure));
    const name = t(...privacyBackendNames[selected]);
    const summary = snapshot.pending ? t("正在启动严格小窗会话", "Starting the strict window session") :
      snapshot.sessionReady ? t("小窗会话已就绪", "Window session is ready") : privacyBackendStatus(snapshot, selected).label;
    const description = `${name} · ${summary}`;
    const failure = !snapshot.failure ? "" : Object.hasOwn(privacyBackendFailures, snapshot.failure) ?
      t(...privacyBackendFailures[snapshot.failure]) :
      t("严格小窗会话未能启动。请尝试换一个后端。", "The strict window session could not start. Choose another backend.");

    for (const [kind, id] of [
      ["wireless", "backendWirelessStatus"], ["root", "backendRootStatus"], ["shizuku", "backendShizukuStatus"],
    ]) {
      const { label, tone } = privacyBackendStatus(snapshot, kind);
      chip(id, label, tone);
    }
    backendOptions.forEach(option => { option.checked = selected === option.value; });
    text("privacyBackendNoticeStatus", description);
    text("backendSelectionStatus", description);
    const rootDenialGuide = root && selectedStatus === "rootDenied" && snapshot.failure === "ROOT_DENIED";
    showMessage("privacyBackendNoticeFailure", rootDenialGuide ? "" : failure);
    showMessage("backendSelectionFailure", failure);
    const pairLabel = rePair ? t("重新配对", "Pair again") : t("开始配对", "Start pairing");
    text("backendPairAction", pairLabel);
    text("privacyPairAction", pairLabel);
    $("backendPairAction").hidden = !wireless;
    $("privacyPairAction").hidden = !wireless || (snapshot.sessionReady && !failure);
    $("backendPairAction").disabled = Boolean(snapshot.pending);
    $("privacyPairAction").disabled = Boolean(snapshot.pending);
    $("backendRootManual").hidden = !root || snapshot.sessionReady || selectedStatus === "suMissing" || state.rootManagerAvailable === true;
    $("backendMagiskAction").hidden = !root || !state.rootManagerAvailable;
    $("backendShizukuAction").hidden = !shizuku;
    $("backendShizukuGrant").hidden = !shizuku || selectedStatus !== "shizukuPermission";
    $("backendRefreshAction").disabled = Boolean(snapshot.pending);

    const expired = wireless && selectedStatus === "expired" && !snapshot.sessionReady;
    $("homePrivacyExpired").hidden = !expired;
    if (expired) text("homePrivacyExpiredStatus", t(
      "内置无线调试需要重新配对，才能再次打开严格小窗。", "Pair wireless debugging again to reopen the strict window."));
    text("homePrivacyPairAction", t("重新配对", "Pair again"));
    $("homePrivacyPairAction").disabled = Boolean(snapshot.pending);
  }

  function renderWindow() {
    const open = Boolean(state.windowOpen);
    const secure = state.windowProtection === "secure";
    const snapshot = state.privacyBackends || {};
    const pending = Boolean(snapshot.pending);
    const label = secure ? t("兼容保护", "Compatibility protection") :
      open ? t("小窗已开启", "Window open") : t("小窗未开启", "Window closed");
    chip("windowState", label, secure ? "error" : open ? "active" : "idle");
    $("windowScope").dataset.state = open ? "active" : "idle";
    text("windowActionText", open ? t("关闭小窗", "Close window") : pending ?
      t("正在打开小窗…", "Opening window…") : t("打开小窗", "Open window"));
    $("openWindowBtn").disabled = Boolean(pendingWindow) || pending;
    if (secure) showMessage("homeStatus", t("系统可能阻止截图、录屏或共享。", "Android may block screenshots, recording, or sharing."));
    else if (pending || snapshot.failure) showMessage("homeStatus", "");
    else if (!state.status?.startsWith("小窗已开启")) showMessage("homeStatus", state.status);
    else showMessage("homeStatus", "");
    renderRootWindowGuide(snapshot, secure);
    text("statProjection", state.projectionActive ? t("已授权", "Allowed") : t("未授权", "Off"));
    text("statSubtitles", state.subtitleActive ? t("已开启", "On") : t("未开启", "Off"));
    text("statScanCount", state.stats.scanCount || 0);
  }

  function renderRootWindowGuide(snapshot, secure) {
    const rootStatus = snapshot.statuses?.root;
    const show = snapshot.selected === "root" && !snapshot.sessionReady &&
      ["rootAvailable", "rootDenied"].includes(rootStatus);
    $("rootWindowGuide").hidden = !show;
    if (!show) return;
    const opening = Boolean(snapshot.pending);
    const grant = rootStatus === "rootDenied" || snapshot.failure === "ROOT_DENIED";
    text("rootWindowGuideTitle", opening ? t("正在启动严格小窗", "Starting the strict privacy window") :
      grant ? t("检查 Root 授权", "Check root permission") : t("先在 Root 管理器授权", "Grant access in your root manager first"));
    text("rootWindowGuideStatus", opening ? t("正在检查授权并启动小窗会话。", "Checking permission and starting the privacy session.") :
      grant ? t("严格小窗会话未启动。请检查下面的授权步骤。", "The strict privacy session did not start. Check the grant steps below.") :
      t("首次使用需要授权。Magisk 31.1 若未弹出授权框，可按下面的步骤手动授权。", "Grant access before first use. If Magisk 31.1 does not prompt, follow these steps."));
    text("rootWindowNextStep", secure ? t("回到此页，先关闭兼容小窗，再点「打开小窗」。", "Return here, close the compatibility window, then tap Open window.") :
      t("回到此页，再点一次「打开小窗」。", "Return here and tap Open window again."));
    $("rootManagerAction").hidden = opening || !state.rootManagerAvailable;
    $("rootWindowManualLaunch").hidden = opening || Boolean(state.rootManagerAvailable);
  }

  function renderAnalysisBack() {
    const label = analysisBackTarget === "ask" ? t("返回对话", "Back to chat") :
      analysisBackTarget === "privacy" ? t("返回小窗", "Back to window") : t("设置", "Settings");
    text("analysisBackLabel", label);
  }

  function screenCaptureBackend() {
    return state.screenCaptureBackend === "root" ? "root" : "projection";
  }

  function needsScreenSharing(mediaMode) {
    return !state.projectionActive && !(mediaMode === "image" && screenCaptureBackend() === "root");
  }

  function renderScreenRootControls(visible, analysisPending) {
    $("screenRootControls").hidden = !visible;
    if (!visible) return;

    const root = state.screenRootAccess || {};
    const [zh, en, appearance] = screenRootStates[root.status] || screenRootStates.unknown;
    chip("screenRootStatus", t(zh, en), appearance);
    const canOpenMagisk = Boolean(state.rootManagerAvailable);
    const busy = analysisPending || root.status === "checking" || Boolean(root.updating);
    $("screenRootMagiskAction").disabled = !canOpenMagisk || busy;
    $("screenRootRefreshAction").disabled = busy || root.status === "missing";

    const grantHelp = root.status === "denied" && canOpenMagisk ?
      t("请在 Magisk 的「超级用户」里授权，返回这里后会自动检测。", "Grant access on Magisk’s Superuser tab. The app checks again when you return.") :
      !canOpenMagisk ? t("未找到 Magisk 应用。", "The Magisk app was not found.") : "";
    showMessage("screenRootGrantHelp", grantHelp);

    const notificationKnown = root.notificationSupported === true && typeof root.notificationEnabled === "boolean";
    const notification = $("screenRootNotification");
    check(notification, notificationKnown && root.notificationEnabled);
    notification.disabled = busy || !notificationKnown || root.status !== "authorized";
    text("screenRootNotificationHelp", root.updating ?
      t("正在保存设置…", "Saving…") : notificationKnown ?
      t("仅控制 Magisk 对本应用的提示。", "Controls Magisk notifications for this app only.") : root.status === "authorized" ?
      t("当前 Root 管理器的提示设置在这里不可用。", "Notification settings for this Root manager are unavailable here.") :
      t("检测到授权后可设置。", "Available once Root access is verified."));
    showMessage("screenRootNotice", root.message);
  }

  function renderAudioCapability() {
    const capability = state.audioCapability;
    $("audioCapabilityControls").hidden = typeof capability?.status !== "string";
    if ($("audioCapabilityControls").hidden) return;

    const [zh, en, appearance] = audioCapabilityStates[capability.status] || audioCapabilityStates.unchecked;
    chip("audioCapabilityStatus", t(zh, en), appearance);
    const hint = audioCapabilityHints[capability.reason] || audioCapabilityHints[capability.status];
    showMessage("audioCapabilityHelp", hint && t(...hint));

    const toggle = $("microphoneFallback");
    toggle.hidden = typeof bridge?.setMicrophoneFallback !== "function";
    check(toggle, capability.microphoneFallback);
    showMessage("microphoneRecording", capability.microphoneRecording &&
      t("正在用麦克风进行本次听音。", "Recording this audio search with the microphone."));
  }

  function renderAnalysis() {
    renderAnalysisBack();
    const authorized = Boolean(state.projectionActive);
    const projectionStatus = state.projectionConsentPending ? "pending" : state.projectionStatus;
    const projectionProgress = {
      pending: {
        label: t("等待授权", "Awaiting permission"),
        action: t("等待系统授权…", "Awaiting Android permission…"),
        notice: t("请在 Android 弹窗中选择要共享的屏幕或应用。", "Choose the screen or app to share in the Android prompt."),
      },
      starting: {
        label: t("启动中", "Starting"),
        action: t("正在启动屏幕共享…", "Starting screen sharing…"),
        notice: t("Android 已授权，正在建立共享会话。", "Android granted permission. The session is starting."),
      },
      stopping: {
        label: t("停止中", "Stopping"),
        action: t("正在停止屏幕共享…", "Stopping screen sharing…"),
        notice: t("正在释放共享会话。", "The screen-sharing session is closing."),
      },
    }[projectionStatus];
    chip("projectionState", projectionProgress?.label ||
      (authorized ? t("已授权", "Allowed") : t("未授权", "Off")),
    projectionProgress ? "pending" : authorized ? "active" : "idle");
    $("projectionAction").disabled = Boolean(projectionProgress);
    text("projectionAction", projectionProgress?.action ||
      (authorized ? t("停止屏幕共享", "Stop screen sharing") : t("授权屏幕共享", "Allow screen sharing")));
    const projectionMessages = {
      cancelled: t("本次屏幕共享请求已取消。需要时可再次授权。", "Screen sharing was canceled. You can request it again when needed."),
      failed: state.projectionError || t("未能启动屏幕共享。请重新授权。", "Screen sharing could not start. Try allowing access again."),
      stopped: t("已停止屏幕共享。", "Screen sharing stopped."),
      preempted: t("Android 已结束屏幕共享。需要时可再次授权。",
        "Android ended screen sharing. You can request it again when needed."),
    };
    const projectionNotice = projectionProgress?.notice || (authorized ? "" : projectionMessages[projectionStatus]);
    showMessage("projectionNotice", projectionNotice);
    const pending = Boolean(state.analysisPending || pendingAnalysis);
    const secureWindow = state.windowProtection === "secure";
    const sharingRequired = needsScreenSharing("image");
    const captureBackend = screenCaptureBackend();
    $("screenCaptureBackend").value = captureBackend;
    $("screenCaptureBackend").disabled = pending || Boolean(state.reviewingAccess || projectionProgress);
    text("screenCaptureBackendHelp", captureBackend === "root" ?
      t("每次读取整块屏幕的一帧。", "Captures one frame of the entire screen per analysis.") :
      t("默认方式，使用 Android 的屏幕共享会话读取画面。", "Default. Reads the screen from an Android screen-sharing session."));
    renderScreenRootControls(captureBackend === "root", pending);
    renderAudioCapability();
    $("analyzeNow").disabled = pending || sharingRequired || Boolean(state.subtitleActive) || secureWindow;
    $("analyzeNow").dataset.state = pending ? "pending" : "idle";
    $("analysisQuestion").disabled = pending;
    text("analyzeNow", pending ? t("分析中…", "Analyzing…") : t("开始分析", "Analyze"));
    check($("subtitleAction"), state.subtitleActive);
    const hint = secureWindow ? t("请先关闭使用兼容模式的小窗，再分析画面。", "Close the compatibility window before analyzing the screen.") :
      sharingRequired && !projectionNotice ? t("先授权屏幕共享，再开始分析。", "Allow screen sharing before running an analysis.") : "";
    const captionsHint = t("实时字幕正在运行。先关闭字幕，再分析画面。", "Stop live captions before analyzing the screen.");
    showMessage("statusText", state.subtitleActive ? captionsHint : secureWindow ? hint : state.status || hint);

    const result = state.analysisIsText ? "" : state.analysisResult || "";
    const partial = pending && state.analysisPartial;
    $("resultCard").hidden = !result || (pending && !partial);
    $("analysisRetry").hidden = sharingRequired || pending || !result || !state.analysisRetryable;
    if (!result) return;
    const failed = Boolean(state.analysisFailed);
    $("resultCard").dataset.state = failed ? "error" : partial ? "pending" : "active";
    text("resultTitle", failed ? t("分析遇到问题", "Analysis problem") : t("分析结果", "Analysis result"));
    chip("resultState", failed ? t("未完成", "Incomplete") : partial ? t("生成中", "Receiving") :
      t("已完成", "Complete"), failed ? "error" : partial ? "pending" : "active");
    text("resultText", result);
    const timestamp = Number(state.stats.lastScanAt);
    text("lastScan", timestamp > 0 ? new Date(timestamp).toLocaleString(language) : "—");
    text("analysisCount", state.stats.scanCount || 0);
  }

  function render() {
    text("currentSection", t(...pageTitles[page]));
    renderPreferences();
    renderPrivacyBackends();
    renderWindow();
    renderAnalysis();
    renderStyle();
    updateModelSummary();
    renderAccount();
    renderHistoryItem();
    renderAsk();
    renderModels();
    renderWebSearch();
    renderSettingsHub();
    const update = read("getAppUpdate");
    renderUpdateBanner(update);
    $("crashNotice").hidden = !state.crashPending;
    if ($("logsSheet").open) renderDiagnostics();
    if ($("appUpdateSheet").open) renderAppUpdate(update);
  }

  function refresh() {
    const next = read("getState");
    if (next.analysisPending || next.analysisRevision !== state.analysisRevision ||
        (next.screenCaptureBackend !== "root" && next.projectionActive === false)) {
      clearTimeout(pendingAnalysis);
      pendingAnalysis = null;
    }
    if (pendingWindow && (Boolean(next.windowOpen) !== windowSnapshot.open ||
        next.status !== windowSnapshot.status || next.privacyBackends?.pending || next.privacyBackends?.failure)) {
      clearTimeout(pendingWindow);
      pendingWindow = null;
    }
    const historyChanged = next.historyRevision !== state.historyRevision;
    state = { ...state, ...next };
    if (next.access && accessTitles[next.access === "web" ? "none" : next.access]) {
      access = next.access === "web" ? "none" : next.access;
      accessChanging = false;
    }
    if ($("modelsSheet")?.open || $("modelSheet")?.open) models = read("getModelCatalog");
    if ($("searchSheet")?.open) searchResults = read("getSearchState");
    if (historyChanged) {
      tokenUsage = read("getTokenUsage");
      if (drawer.isOpen()) loadHistory();
    }
    if (page === "account") detailUsage = read("getDetailedTokenUsage");
    style = { ...style, ...read("getOverlayStyle") };
    render();
  }

  function navigate(name, focus = false, motion = true) {
    const index = pages.indexOf(name);
    if (index < 0 || page === name) return;
    const direction = index - pages.indexOf(page);
    if (name === "analysis") {
      analysisBackTarget = page === "privacy" || page === "ask" ? page : "settings";
      renderAnalysisBack();
    }
    pageScroll.set(page, window.scrollY);
    pageAnimation?.cancel();
    $("page-" + page).hidden = true;
    page = name;
    const section = $("page-" + name);
    section.hidden = false;
    if (name === "account") {
      detailUsage = read("getDetailedTokenUsage");
      renderSettingsHub();
    }
    if (name === "backends" || name === "privacy") call("refreshPrivacyBackends");
    text("currentSection", t(...pageTitles[name]));
    window.scrollTo(0, pageScroll.get(name) || 0);
    if (focus) focusPage();
    pageAnimation = motion ? window.SeransMotion.enterPage(section, direction) : null;
  }

  function focusPage() {
    const heading = $("page-" + page).querySelector("h1");
    (page === "ask" && $("homeStarter")?.hidden ? $("homeMode") : heading)?.focus({ preventScroll: true });
  }

  function back() {
    const sheet = document.querySelector("dialog[open]");
    const panel = openDrawer();
    if (sheet) sheet.close();
    else if (panel) panel.close();
    else if (page === "analysis") navigate(analysisBackTarget, true);
    else if (settingsPages.has(page)) navigate("settings", true);
    else if (page !== "ask") navigate("ask", true);
    else return false;
    return true;
  }

  function setLanguage(next, save) {
    language = next === "en" ? "en" : "zh-CN";
    document.documentElement.lang = language;
    localized.forEach(({ node, text: original, label, placeholder }) => {
      if (original !== null) node.textContent = t(original, node.dataset.en);
      if (node.hasAttribute("data-en-label")) node.setAttribute("aria-label", t(label, node.dataset.enLabel));
      if (node.hasAttribute("data-en-placeholder")) node.setAttribute("placeholder", t(placeholder, node.dataset.enPlaceholder));
    });
    press($("languageChinese"), language === "zh-CN");
    press($("languageEnglish"), language === "en");
    if (save) {
      try { localStorage.setItem("serans_lang", language === "en" ? "en" : "zh"); } catch { /* storage may be disabled */ }
    }
    render();
    if (drawer.isOpen()) renderHistoryList();
  }

  function setTheme(theme, save = true) {
    state.theme = theme === "night" ? "night" : "day";
    if (save) call("saveTheme", state.theme);
    if (save && !bridge) {
      try { localStorage.setItem("serans_theme", state.theme); } catch { /* storage may be disabled */ }
    }
    renderPreferences();
  }

  function setZoom(value) {
    state.textZoom = Number(value);
    call("setTextZoom", state.textZoom);
    renderPreferences();
  }

  function openModel() {
    if (!nativeAction()) return;
    model = read("getAnalysisConfig");
    render();
    $("apiEndpoint").value = model.endpoint || "";
    $("apiModel").value = model.model || "";
    $("apiKey").value = "";
    $("apiClearKey").checked = false;
    $("apiClearKeyOption").hidden = !model.hasKey;
    $("apiImageInput").checked = Boolean(model.imageInput);
    $("apiAudioInput").checked = Boolean(model.audioInput);
    text("apiKeyHint", model.hasKey ? t("已保存密钥。留空可保留同一服务的密钥。", "A key is saved. Leave blank to keep it for the same service.") : t("尚未保存密钥", "No saved key"));
    showMessage("modelError", "");
    models = {};
    renderModels();
    $("modelSheet").showModal();
  }

  function saveModel(event) {
    event.preventDefault();
    const response = call("saveAnalysisConfig",
      $("apiEndpoint").value.trim(), $("apiKey").value, $("apiModel").value.trim(),
      $("apiImageInput").checked, $("apiAudioInput").checked, $("apiClearKey").checked);
    if (response !== "") {
      showMessage("modelError", response || t("保存失败，请重试。", "Couldn't save. Try again."));
      return;
    }
    model = read("getAnalysisConfig");
    refresh();
    $("modelSheet").close();
    notify(t("模型配置已保存", "Model configuration saved"));
  }

  function renderModels() {
    const savedList = $("availableModels");
    const draftList = $("draftModelOptions");
    const entries = Array.isArray(models.models) ? models.models : [];
    if (draftList) {
      const options = models.draft ? entries : [];
      const signature = JSON.stringify([language, options]);
      if (draftList.dataset.models !== signature) {
        draftList.dataset.models = signature;
        draftList.replaceChildren(new Option(t("从服务商列表中选择", "Choose a provider model"), ""),
          ...options.map(entry => new Option(entry.name && entry.name !== entry.id
            ? entry.name + " · " + entry.id : entry.id, entry.id)));
        draftList.hidden = !options.length;
      }
    }
    if ($("draftModelStatus")) {
      showMessage("draftModelStatus", models.draft && (models.loading ?
        t("正在读取服务商模型…", "Loading provider models…") :
        models.error || (entries.length ? t("选中的模型 ID 会填到上方。", "Selecting a model fills in its ID above.") : "")));
      $("refreshDraftModels").disabled = Boolean(models.draft && models.loading);
    }
    if (!savedList) return;
    const visible = models.draft ? [] : entries;
    const signature = JSON.stringify([model.model, language, visible]);
    if (savedList.dataset.models !== signature) {
      savedList.dataset.models = signature;
      savedList.replaceChildren(...visible.map(entry => {
        const button = document.createElement("button");
        button.type = "button";
        button.className = "chat-sheet-option model-result";
        button.dataset.model = entry.id;
        button.setAttribute("aria-pressed", String(entry.id === model.model));
        const copy = document.createElement("span");
        const label = document.createElement("strong");
        label.textContent = entry.name || entry.id;
        copy.append(label);
        if (entry.name && entry.name !== entry.id) {
          const id = document.createElement("small");
          id.textContent = entry.id;
          copy.append(id);
        }
        button.append(copy);
        return button;
      }));
    }
    const hint = !models.draft && models.loading ? t("正在读取服务商模型…", "Loading provider models…") :
      (!models.draft && models.error) || (!visible.length ?
        t("从已配置的 API 服务商读取模型，或手动输入模型 ID。", "Fetch models from your API provider or enter a model ID.") : "");
    if ($("modelListStatus")) showMessage("modelListStatus", hint);
    if ($("refreshModels")) $("refreshModels").disabled = Boolean(!models.draft && models.loading);
  }

  function openModelPicker() {
    const sheet = $("modelsSheet");
    if (!sheet) return openModel();
    models = read("getModelCatalog");
    renderModels();
    if (!sheet.open) sheet.showModal();
  }

  function showUsage() {
    navigate("account", true);
    $("usageDashboard")?.scrollIntoView({ block: "start" });
  }

  function openWebSearch(query = "") {
    if (state.webSearch === false) {
      notify(t("联网搜索已在设置中关闭。", "Web search is disabled in Settings."));
      return;
    }
    $("webQuery").value = query;
    searchResults = {};
    renderWebSearch();
    if (!$("searchSheet").open) $("searchSheet").showModal();
    if (!query) $("webQuery").focus();
  }

  function renderWebSearch() {
    const list = $("webSearchResults");
    if (!list) return;
    const supported = Boolean(model.hasKey && model.searchSupported && state.deepSeekSearch !== false);
    $("apiWebSearch").hidden = !supported;
    $("apiSearchCost").hidden = !supported;
    $("apiWebSearch").disabled = Boolean(searchResults.loading);
    const entries = searchResults.results;
    const signature = JSON.stringify(entries || null);
    if (list.dataset.results !== signature) {
      list.dataset.results = signature;
      list.replaceChildren(...(entries || []).map((entry, index) => {
        const button = document.createElement("button");
        button.type = "button";
        button.className = "chat-sheet-option search-result";
        button.dataset.searchIndex = index;
        const slot = document.createElement("span");
        const title = document.createElement("strong");
        title.textContent = entry.title || entry.url;
        const summary = document.createElement("small");
        summary.textContent = entry.snippet || entry.url;
        slot.append(title, summary);
        button.append(slot);
        return button;
      }));
    }
    showMessage("webSearchStatus", searchResults.loading ? t("正在搜索…", "Searching…") : searchResults.error ||
      (entries && !entries.length ? t("没有找到匹配结果。", "No results found.") : ""));
  }

  function renderDiagnostics() {
    const report = read("getDiagnosticReport");
    const overlay = report.overlay || {};
    const modes = {
      excluded: t("严格保护", "Strict protection"),
      secure: t("兼容保护", "Compatibility protection"),
      off: t("未开启", "Off"),
    };
    const hiddenApi = {
      not_checked: t("尚未检查", "Not checked"),
      surface_unavailable: t("图层不可用", "Surface unavailable"),
      blocked: t("已被拦截", "Blocked"),
      available: t("可用", "Available"),
      transaction_failed: t("图层事务失败", "Surface transaction failed"),
    };
    const rows = [
      [t("保护模式", "Protection mode"), modes[overlay.mode]],
      [t("悬浮权限", "Overlay permission"), typeof overlay.overlayAllowed === "boolean"
        ? (overlay.overlayAllowed ? t("已允许", "Allowed") : t("未允许", "Denied")) : null],
      [t("隐藏 API", "Hidden API"), hiddenApi[overlay.hiddenApi]],
      [t("最近失败", "Last failure"), overlay.recentFailure],
      [t("最近崩溃", "Last crash"), report.crash?.at
        ? new Date(report.crash.at).toLocaleString(language) + " · " + report.crash.kind : null],
    ];
    const summary = $("diagnosticSummary");
    summary.replaceChildren();
    for (const [label, value] of rows) {
      const term = document.createElement("dt");
      const detail = document.createElement("dd");
      term.textContent = label;
      detail.textContent = value || "—";
      summary.append(term, detail);
    }
    const exportStatus = state.diagnosticExportStatus;
    const statusText = {
      saved: t("诊断文件已保存。", "Diagnostics saved."),
      failed: t("诊断文件保存失败，可以重试。", "Could not save diagnostics. Please try again."),
      cancelled: t("已取消导出。", "Export cancelled."),
      writing: t("正在保存诊断文件…", "Saving diagnostics…"),
    }[exportStatus];
    $("exportDiagnostics").disabled = !bridge || exportStatus === "writing" || exportStatus === "choosing";
    $("diagnosticExportStatus").hidden = !statusText;
    text("diagnosticExportStatus", statusText || "");
    const items = report.events;
    const list = $("logList");
    list.replaceChildren();
    if (!Array.isArray(items) || !items.length) {
      const item = document.createElement("li");
      item.textContent = t("本次启动暂无诊断事件。", "No diagnostics in this session.");
      list.append(item);
    } else {
      items.slice().reverse().forEach(event => {
        const item = document.createElement("li");
        item.textContent = new Date(event.at).toLocaleTimeString(language) + " · " + event.event;
        list.append(item);
      });
    }
  }

  function showLogs() {
    renderDiagnostics();
    if (!$("logsSheet").open) $("logsSheet").showModal();
  }

  function renderAppUpdate(update) {
    const status = update.status || "idle";
    const messages = {
      idle: ["检查 GitHub 发布版本，或选择手机中已有的更新包。", "Check GitHub Releases or choose an APK on this phone."],
      checking: ["正在检查更新…", "Checking for updates…"],
      current: ["没有比当前版本更新的已发布版本。", "No newer release is available."],
      available: ["发现新版本。下载完成后可以在这里安装。", "A new release is available. You can install it here after downloading."],
      downloading: ["正在下载更新包…", "Downloading the update…"],
      selecting: ["请在系统文件选择器中选择更新包。", "Choose the update package in the system file picker."],
      verifying: ["正在验证更新包…", "Verifying the package…"],
      ready: ["更新包已通过验证。打开系统安装器后，点击「更新」确认。", "Package verified. Confirm the update in the Android installer."],
      permission_required: ["请允许 SERANS-ATE 安装应用，返回这里继续。", "Allow SERANS-ATE to install apps, then return here to continue."],
      installing: ["请在 Android 安装器中确认更新。", "Confirm the update in the Android installer."],
      cancelled: ["已取消。", "Cancelled."],
      network_error: ["暂时无法访问 GitHub。请稍后重试，或选择本地 APK。", "Could not reach GitHub. Try again or choose a local APK."],
      no_asset: ["这个发布版本还没有可安装的 APK。", "This release has no installable APK yet."],
      reading_error: ["无法读取所选文件，请重新选择。", "Could not read the selected file. Choose it again."],
      invalid_apk: ["更新包未通过验证。请选择包名和签名匹配、版本更新的 SERANS-ATE 安装包。", "Verification failed. Choose a newer SERANS-ATE APK with the same package name and signing certificate."],
      installer_error: ["无法完成系统安装，可以重试。", "Android could not complete the installation. You can retry."],
    };
    const busy = ["checking", "downloading", "selecting", "verifying", "installing"].includes(status);
    const canDownload = update.canDownload ?? (status === "available");
    const action = $("appUpdateNext");
    const candidate = String(update.version || "");
    text("appUpdateInstalled", update.installedVersion || state.versionName || "—");
    text("appUpdateCandidate", candidate);
    $("appUpdateCandidateLabel").hidden = !candidate;
    $("appUpdateCandidate").hidden = !candidate;
    text("appUpdateStatus", t(...(messages[status] || messages.idle)));
    $("appUpdateStatus").dataset.state = ["network_error", "no_asset", "reading_error", "invalid_apk", "installer_error"].includes(status) ? "error" : status;
    action.hidden = !canDownload && !update.canInstall;
    action.disabled = busy;
    action.dataset.method = canDownload ? "downloadAppUpdate" : "installAppUpdate";
    text("appUpdateNext", canDownload ? t("下载更新", "Download update")
      : status === "permission_required" ? t("允许安装应用", "Allow app installation") : t("安装更新", "Install update"));
    $("appUpdateCheck").disabled = busy;
    $("appUpdateLocal").disabled = busy;
  }

  function renderUpdateBanner(update) {
    const banner = $("updateBanner");
    const { status } = update;
    const version = String(update.version || "").trim();
    const canDownload = update.canDownload ?? (status === "available");
    const active = ["downloading", "verifying", "installing"].includes(status);
    banner.hidden = !version || !(canDownload || update.canInstall || active);
    if (banner.hidden) return;
    const labels = {
      downloading: [`正在下载 ${version}`, `Downloading ${version}`],
      verifying: [`正在验证 ${version}`, `Verifying ${version}`],
      installing: [`正在安装 ${version}`, `Installing ${version}`],
    };
    text("updateBannerText", t(...(labels[status] || (canDownload
      ? [`发现新版本 ${version}`, `Version ${version} is available`]
      : [`新版本 ${version} 待安装`, `Version ${version} is ready to install`]))));
  }

  function showAppUpdate() {
    renderAppUpdate(read("getAppUpdate"));
    if (!$("appUpdateSheet").open) $("appUpdateSheet").showModal();
  }

  function renderSettingsHub() {
    const version = typeof state.versionName === "string" && state.versionName ? state.versionName : "0.20.12";
    if ($("aboutVersion")) text("aboutVersion", version);
    text("aboutFingerprint", state.signingFingerprintSha256 || "—");
    const manufacturer = {
      xiaomi: t("小米、Redmi、POCO", "Xiaomi, Redmi, POCO"),
      huawei: t("华为、荣耀", "Huawei, Honor"),
      samsung: "Samsung",
      vivo: "vivo, iQOO",
      oppo: "OPPO, OnePlus, realme",
    }[state.oemBackgroundFamily];
    const manual = t("需手动核对", "Check manually");
    settingsHub?.update({
      lang: language, model, access: t(...accessTitles[access]),
      webSearch: state.webSearch !== false, magicContext: state.magicContext,
      deepSeekSearch: state.deepSeekSearch !== false,
      compatibilityWindow: Boolean(state.compatibilityWindow),
      privacyBackendName: t(...privacyBackendNames[currentPrivacyBackend()]),
      overlayEntrance: state.overlayEntrance ?? (state.island ? "capsule" : "off"),
      entranceFallback: state.entranceFallback,
      legacyOverlayEntrance: Boolean(bridge && typeof bridge.setOverlayEntrance !== "function"),
      reduceMotion: state.reduceMotion, notifications: state.notifications,
      background: state.background, workspace: state.workspace, version,
      overlayAllowed: state.overlayAllowed,
      batteryStatus: typeof state.background === "boolean"
        ? (state.background ? t("已排除优化", "Exempt") : t("系统优化中", "Optimized")) : "",
      screenSharingStatus: typeof state.projectionActive === "boolean"
        ? (state.projectionActive ? t("共享中", "Sharing") : t("尚未共享", "Not sharing")) : "",
      oemSettingsStatus: manufacturer ? manual + " · " + manufacturer : manual,
    });
    const dash = $("usageDashboard");
    if (page === "account" && dash) {
      const revision = JSON.stringify([language, detailUsage]);
      if (dash.dataset.usage !== revision) {
        dash.dataset.usage = revision;
        window.SeransSettingsHub?.renderUsage(dash, detailUsage, language);
      }
    }
  }

  function hubAction(name, value) {
    switch (name) {
      case "access": $("accessSheet").showModal(); break;
      case "apiConfig": openModel(); break;
      case "modelPicker": openModelPicker(); break;
      case "usage": showUsage(); break;
      case "logs": showLogs(); break;
      case "appUpdate": showAppUpdate(); break;
      case "workspace": if (nativeAction()) call("openWorkspace"); break;
      case "compatibilityWindow":
        if (nativeAction()) call("setCompatibilityWindow", Boolean(value));
        break;
      case "overlayEntrance":
        if (!nativeAction()) return;
        if (typeof bridge.setOverlayEntrance === "function") {
          call("setOverlayEntrance", value);
        } else if (value === "capsule" || value === "off") {
          if (call("setSetting", "island", value === "capsule") === true) refresh();
        }
        break;
      case "magicContext":
      case "reduceMotion":
      case "webSearch":
      case "deepSeekSearch":
        if (bridge && call("setSetting", name, Boolean(value)) !== true) return;
        state[name] = Boolean(value);
        render();
        break;
      default: {
        const screens = { notificationSettings: "notifications", backgroundSettings: "background",
          appPermissions: "permissions", overlayPermissions: "overlay",
          oemStartup: "oemStartup", oemBackground: "oemBackground" };
        if (screens[name] && nativeAction()) call("openSystemSettings", screens[name]);
      }
    }
  }

  function requestWindowChange(close) {
    windowSnapshot = { open: Boolean(state.windowOpen), status: state.status };
    pendingWindow = setTimeout(() => {
      pendingWindow = null;
      refresh();
    }, 1000);
    renderWindow();
    call(close ? "closeWindow" : "openWindow");
  }

  function setOpacity(value) {
    style.opacity = Number(value);
    renderStyle();
  }

  function saveStyle() {
    call("setOverlayStyle", style.color, style.opacity);
  }

  const shell = document.querySelector(".app");
  const workspace = $("workspace");
  function drawerOptions(element, trigger, close, update) {
    return {
      drawer: element, trigger, close,
      onChange(open) {
        trigger.setAttribute("aria-expanded", String(open));
        workspace.inert = shell.hasAttribute("data-drawer-visible") || shell.hasAttribute("data-quick-visible");
        if (open) {
          element.inert = false;
          element.removeAttribute("aria-hidden");
          element.setAttribute("aria-modal", "true");
          update?.();
          requestAnimationFrame(() => {
            if (!element.inert && !element.contains(document.activeElement)) {
              close.focus({ preventScroll: true });
                if (!element.contains(document.activeElement)) {
                  requestAnimationFrame(() => {
                    if (!element.inert && !element.contains(document.activeElement)) close.focus({ preventScroll: true });
                  });
                }
            }
          });
          return;
        }
        if (!workspace.inert) {
            if (nextDrawerPage) focusPage();
            else trigger.focus({ preventScroll: true });
          nextDrawerPage = null;
        }
        element.inert = true;
        element.setAttribute("aria-hidden", "true");
        element.removeAttribute("aria-modal");
      },
    };
  }
  const historyPanel = $("sideDrawer");
  const quickPanel = $("quickDrawer");
  const drawer = window.SeransDrawer.mount({
    shell,
    scrim: $("sideScrim"),
    ...drawerOptions(historyPanel, $("drawerTrigger"), $("drawerClose"), loadHistory),
    right: drawerOptions(quickPanel, $("quickTrigger"), $("quickClose")),
  });
  function openDrawer() {
    if (drawer.isOpen()) return drawer;
    return drawer.right.isOpen() ? drawer.right : null;
  }
  function visitFromDrawer(destination, panel = drawer) {
    nextDrawerPage = destination;
    navigate(destination, false, false);
    panel.close();
  }
  $("drawerHome").addEventListener("click", () => visitFromDrawer("privacy"));
  $("drawerSettings").addEventListener("click", () => visitFromDrawer("settings"));
  $("drawerNew").addEventListener("click", () => {
    if (!ask?.pending) {
      ask = null;
      mediaRun = null;
      priorTextTurn = null;
      access = "workspace";
      mode = "text";
      call("resetConversationAccess");
      $("askInput").value = "";
      renderAsk();
    }
    visitFromDrawer("ask");
  });
  document.querySelectorAll("[data-go]").forEach(button => {
    button.addEventListener("click", () => navigate(button.dataset.go, true));
  });
  quickPanel.querySelectorAll("[data-quick-go]").forEach(button => {
    button.addEventListener("click", () => visitFromDrawer(button.dataset.quickGo, drawer.right));
  });
  $("historySearch").addEventListener("input", () => {
    clearTimeout(historySearchTimer);
    historySearchTimer = setTimeout(loadHistory, 160);
  });
  filterButtons.forEach(button => button.addEventListener("click", () => {
    clearTimeout(historySearchTimer);
    historyFilter = button.dataset.historyFilter;
    filterButtons.forEach(candidate => press(candidate, candidate === button));
    loadHistory();
  }));
  $("historyMore").addEventListener("click", () => loadHistory(true));
  function openHistory(id) {
    const item = read("getHistoryItem", id);
    if (!item.id) {
      loadHistory();
      return;
    }
    historyItem = item;
    renderHistoryItem();
    pageScroll.delete("history");
    visitFromDrawer("history");
    window.scrollTo(0, 0);
  }
  $("drawerRecent").addEventListener("click", () => openHistory(recentHistoryId));
  $("historyGroups").addEventListener("click", event => {
    const button = event.target.closest("[data-history-id]");
    if (button) openHistory(button.dataset.historyId);
  });
  document.addEventListener("keydown", event => {
    const open = openDrawer();
    if (!open) return;
    if (event.key === "Escape") {
      event.preventDefault();
      open.close();
    } else if (event.key === "Tab") {
      const element = open === drawer ? historyPanel : quickPanel;
      const buttons = [...element.querySelectorAll("button:not(:disabled):not([hidden]), input:not(:disabled)")];
      const edge = event.shiftKey ? buttons[0] : buttons.at(-1);
      if (document.activeElement === edge) {
        event.preventDefault();
        (event.shiftKey ? buttons.at(-1) : buttons[0]).focus();
      }
    }
  });
  document.querySelectorAll("[data-dismiss]").forEach(button => {
    button.addEventListener("click", () => button.closest("dialog").close());
  });
  document.querySelectorAll("dialog").forEach(sheet => {
    sheet.addEventListener("click", event => {
      if (event.target !== sheet) return;
      const bounds = sheet.getBoundingClientRect();
      if (event.clientX < bounds.left || event.clientX > bounds.right ||
          event.clientY < bounds.top || event.clientY > bounds.bottom) sheet.close();
    });
  });
  $("openWindowBtn").addEventListener("click", () => {
    if (!nativeAction()) return;
    if (state.windowOpen) $("closeSheet").showModal();
    else requestWindowChange(false);
  });
  $("rootManagerAction").addEventListener("click", () => {
    if (state.rootManagerAvailable && nativeAction()) call("openSystemSettings", "rootManager");
  });
  for (const option of backendOptions) {
    option.addEventListener("change", () => {
      const requested = option.value;
      // Native owns confirmation and persistence. Retain the shown selection until native reports the change.
      renderPrivacyBackends();
      if (requested !== currentPrivacyBackend() && nativeAction()) call("selectPrivacyBackend", requested);
    });
  }
  document.querySelectorAll("[data-wireless-pair]").forEach(button => button.addEventListener("click", () => {
    if (currentPrivacyBackend() === "wireless" && nativeAction()) call("startWirelessPairing");
  }));
  document.querySelectorAll("[data-compatibility-open]").forEach(button => button.addEventListener("click", () => {
    if (nativeAction()) {
      navigate("privacy", true);
      call("openCompatibilityWindow");
    }
  }));
  $("backendRefreshAction").addEventListener("click", () => {
    if (nativeAction()) call("refreshPrivacyBackends");
  });
  $("backendMagiskAction").addEventListener("click", () => {
    if (state.rootManagerAvailable && nativeAction()) call("openSystemSettings", "rootManager");
  });
  $("backendShizukuAction").addEventListener("click", () => {
    if (nativeAction()) call("openSystemSettings", "shizuku");
  });
  $("privacyProjectionSettings").addEventListener("click", () => navigate("analysis", true));
  $("analysisBack").addEventListener("click", () => navigate(analysisBackTarget, true));
  $("confirmClose").addEventListener("click", () => {
    $("closeSheet").close();
    requestWindowChange(true);
  });
  $("projectionAction").addEventListener("click", () => {
    if (!$("projectionAction").disabled && nativeAction()) call("toggleProjection");
  });
  $("screenCaptureBackend").addEventListener("change", event => {
    const requested = event.currentTarget.value;
    const selected = screenCaptureBackend();
    event.currentTarget.value = selected;
    if (requested !== selected && nativeAction()) call("setScreenCaptureBackend", requested);
  });
  $("screenRootMagiskAction").addEventListener("click", event => {
    if (!event.currentTarget.disabled && nativeAction()) call("openSystemSettings", "screenCaptureMagisk");
  });
  $("screenRootRefreshAction").addEventListener("click", event => {
    if (!event.currentTarget.disabled && nativeAction()) call("refreshScreenRootAccess");
  });
  $("screenRootNotification").addEventListener("click", event => {
    const toggle = event.currentTarget;
    if (!toggle.disabled && nativeAction()) call("setScreenRootNotification", toggle.getAttribute("aria-checked") !== "true");
  });
  $("microphoneFallback").addEventListener("click", event => {
    if (!event.currentTarget.hidden && !$("audioCapabilityControls").hidden) {
      call("setMicrophoneFallback", !state.audioCapability.microphoneFallback);
    }
  });
  $("analyzeNow").addEventListener("click", () => {
    if ($("analyzeNow").disabled || !nativeAction()) return;
    pendingAnalysis = setTimeout(() => {
      pendingAnalysis = null;
      refresh();
    }, 1500);
    renderAnalysis();
    const question = $("analysisQuestion").value.trim();
    if (question) call("analyzeQuestion", question);
    else call("analyzeScreen");
  });
  $("analysisRetry").addEventListener("click", () => {
    if (!$("analysisRetry").hidden && nativeAction()) call("retryAnalysis");
  });
  function trackAsk(question) {
    mediaRun = null;
    ask = { question, revision: state.analysisRevision, pending: true };
    $("askInput").value = "";
    renderAsk();
    clearTimeout(askTimer);
    askTimer = setTimeout(() => {
      refresh();
      if (ask?.pending && !state.analysisPending) {
        ask.pending = false;
        ask.failed = true;
        ask.answer = t("请求未能启动，请重试。", "The request did not start. Try again.");
        renderAsk();
      }
    }, 2500);
  }

  $("askRetry").addEventListener("click", () => {
    if ($("askRetry").hidden || !nativeAction()) return;
    const previous = ask;
    if (previous.media) {
      mediaRun = { question: previous.question, media: previous.media, revision: state.analysisRevision };
      ask = null;
      renderAsk();
    } else {
      trackAsk(previous.question);
    }
    call("retryAnalysis");
  });

  function startMedia() {
    if (!nativeAction() || ask?.pending || state.analysisPending || state.reviewingAccess || accessChanging) return;
    const question = $("askInput").value.trim();
    if (access === "none") {
      openWebSearch(question);
      return;
    }
    if (mode === "text") return;
    if (needsScreenSharing(mode) && !state.subtitleActive) {
      navigate("analysis", true);
      return;
    }
    const nativeMode = { image: "vision", audio: "audio", subtitle: "captions" }[mode];
    if (["image", "audio"].includes(mode) && !state.subtitleActive) {
      mediaRun = { question: question || t(...modeTitles[mode]), media: mode, revision: state.analysisRevision };
    }
    call("runMediaMode", nativeMode, question);
  }

  $("askForm").addEventListener("submit", event => {
    event.preventDefault();
    const question = $("askInput").value.trim();
    if (!nativeAction() || ask?.pending || state.analysisPending || accessChanging) return;
    if (mode !== "text" || access === "none") {
      startMedia();
      return;
    }
    if (!question || state.subtitleActive) return;
    trackAsk(question);
    const context = state.magicContext && priorTextTurn ? [
      t("上一轮提问", "Previous question"), priorTextTurn.question.slice(0, 720),
      t("上一轮回答", "Previous answer"), priorTextTurn.answer.slice(0, 1450),
    ].join("\n") : "";
    if (typeof bridge.askWithContext === "function") call("askWithContext", question, context);
    else call("askTextQuestion", question);
  });

  $("homeModels")?.addEventListener("click", openModelPicker);
  $("homeMode")?.addEventListener("click", () => $("modeSheet").showModal());
  $("homeAccess")?.addEventListener("click", () => $("accessSheet").showModal());
  $("homeRunMode")?.addEventListener("click", startMedia);
  $("mediaSearch")?.addEventListener("click", () => {
    const answer = ask?.answer?.trim();
    if (answer) openWebSearch(answer.split(/\r?\n/)[0].slice(0, 256));
  });
  document.querySelectorAll("[data-mode]").forEach(button => button.addEventListener("click", () => {
    mediaRun = null;
    mode = button.dataset.mode;
    if (ask?.failed) ask = null;
    button.closest("dialog").close();
    renderAsk();
  }));
  document.querySelectorAll("[data-access]").forEach(button => button.addEventListener("click", () => {
    const selected = button.dataset.access;
    if (selected !== access) {
      mediaRun = null;
      const changed = call("setConversationAccess", selected === "none" ? "web" : selected);
      if (bridge && changed === true) accessChanging = true;
      else if (!bridge || changed === undefined) access = selected;
    }
    button.closest("dialog").close();
    renderAsk();
  }));
  document.querySelectorAll("[data-home-action]").forEach(button => button.addEventListener("click", () => {
    const action = button.dataset.homeAction;
    if (action in modeTitles) {
      mediaRun = null;
      mode = action;
      if (ask?.failed) ask = null;
      renderAsk();
      startMedia();
      return;
    }
    switch (action) {
      case "workspace": hubAction("workspace"); break;
      case "usage": showUsage(); break;
      case "settings": navigate("settings", true); break;
      case "search": openWebSearch($("askInput").value.trim()); break;
      case "window": navigate("privacy", true); break;
    }
  }));
  $("refreshModels")?.addEventListener("click", () => {
    if (!nativeAction()) return;
    call("refreshModelCatalog", "", "", false, false);
    models = read("getModelCatalog");
    renderModels();
  });
  $("refreshDraftModels")?.addEventListener("click", () => {
    if (!nativeAction()) return;
    call("refreshModelCatalog", $("apiEndpoint").value.trim(), $("apiKey").value, true, $("apiClearKey").checked);
    models = read("getModelCatalog");
    renderModels();
  });
  $("draftModelOptions")?.addEventListener("change", event => {
    const entry = models.models?.find(candidate => candidate.id === event.target.value);
    if (!entry) return;
    $("apiModel").value = entry.id;
    if (Array.isArray(entry.inputModalities)) {
      $("apiImageInput").checked = entry.inputModalities.includes("image");
      $("apiAudioInput").checked = entry.inputModalities.includes("audio");
    }
  });
  $("webSearchForm")?.addEventListener("submit", event => {
    event.preventDefault();
    const query = $("webQuery").value.trim();
    if (query && nativeAction()) call("searchWeb", query);
  });
  $("apiWebSearch")?.addEventListener("click", () => {
    const query = $("webQuery").value.trim();
    if (!query || !nativeAction()) return;
    if ([...query].length > 128) {
      showMessage("webSearchStatus", t("DeepSeek 搜索最多接受 128 个字符。", "DeepSeek accepts at most 128 characters."));
      return;
    }
    call("searchWithDeepSeek", query);
    searchResults = read("getSearchState");
    renderWebSearch();
  });
  $("webSearchResults")?.addEventListener("click", event => {
    const button = event.target.closest("[data-search-index]");
    if (button) call("openSearchResult", Number(button.dataset.searchIndex));
  });
  $("searchSheet")?.addEventListener("close", () => {
    call("cancelApiSearch");
    searchResults = {};
  });
  $("availableModels")?.addEventListener("click", event => {
    const button = event.target.closest("[data-model]");
    if (!button || !nativeAction()) return;
    const error = call("selectCatalogModel", button.dataset.model);
    if (error !== "") {
      showMessage("modelListStatus", error || t("无法选择模型。", "Couldn't select model."));
      return;
    }
    $("modelsSheet").close();
    model = read("getAnalysisConfig");
    render();
  });
  $("modelPickerConfig")?.addEventListener("click", () => {
    $("modelsSheet").close();
    openModel();
  });
  $("deleteHistory").addEventListener("click", () => {
    if (historyItem) $("deleteHistorySheet").showModal();
  });
  $("confirmDeleteHistory").addEventListener("click", () => {
    $("deleteHistorySheet").close();
    if (!historyItem || !call("deleteHistoryItem", historyItem.id)) {
      notify(t("删除失败，请重试。", "Couldn't delete the record. Try again."));
      return;
    }
    historyItem = null;
    navigate("ask", true);
    refresh();
  });
  $("subtitleAction").addEventListener("click", () => {
    if (!nativeAction()) return;
    if (!state.projectionActive && !state.subtitleActive) {
      $("projectionAction").focus();
      return;
    }
    call("toggleSubtitles");
  });
  $("resultDetailsToggle").addEventListener("click", event => {
    const button = event.currentTarget;
    const expanded = button.getAttribute("aria-expanded") !== "true";
    button.setAttribute("aria-expanded", String(expanded));
    window.SeransMotion.setExpanded($("resultDetails"), expanded);
  });
  $("modelOpen").addEventListener("click", openModel);
  $("apiJump").addEventListener("click", openModel);
  $("refreshAccountBalance").addEventListener("click", () => {
    if (!model.balanceSupported || !model.hasKey || !nativeAction()) return;
    call("refreshAccountBalance");
  });
  $("modelForm").addEventListener("submit", saveModel);
  $("modelSheet").addEventListener("close", () => { $("apiKey").value = ""; });
  $("permissionsOpen").addEventListener("click", () => {
    if (nativeAction()) call("openPermissionSettings");
  });
  $("themeQuick").addEventListener("click", () => setTheme(state.theme === "day" ? "night" : "day"));
  $("themeDay").addEventListener("click", () => setTheme("day"));
  $("themeNight").addEventListener("click", () => setTheme("night"));
  $("languageChinese").addEventListener("click", () => setLanguage("zh-CN", true));
  $("languageEnglish").addEventListener("click", () => setLanguage("en", true));
  $("zoomSlider").addEventListener("input", event => setZoom(event.target.value));
  $("zoomReset").addEventListener("click", () => setZoom(100));
  $("licenseOpen").addEventListener("click", () => $("licenseSheet").showModal());
  if (window.SeransResponsibleUse) {
    $("responsibleUseOpen").hidden = false;
    $("responsibleUseOpen").addEventListener("click", () => {
      const content = window.SeransResponsibleUse[language];
      const elements = content.split(/\r?\n\s*\r?\n/).map(block => {
        const heading = block.startsWith("### ");
        const element = document.createElement(heading ? "h3" : "p");
        element.textContent = heading ? block.slice(4) : block;
        return element;
      });
      $("responsibleUseBody").replaceChildren(...elements);
      $("responsibleUseSheet").showModal();
    });
  }
  $("crashNoticeOpen").addEventListener("click", () => {
    showLogs();
    call("dismissCrashNotice");
  });
  $("crashNoticeDismiss").addEventListener("click", () => call("dismissCrashNotice"));
  $("exportDiagnostics").addEventListener("click", () => call("exportDiagnosticReport"));
  $("updateBanner").addEventListener("click", showAppUpdate);

  $("appUpdateCheck").addEventListener("click", () => {
    if (nativeAction()) call("checkAppUpdate");
  });
  $("appUpdateLocal").addEventListener("click", () => {
    if (nativeAction()) call("chooseAppUpdateFile");
  });
  $("appUpdateNext").addEventListener("click", event => {
    if (!nativeAction()) return;
    if (event.currentTarget.dataset.method === "downloadAppUpdate") call("downloadAppUpdate");
    else call("installAppUpdate");
  });
  $("appearanceToggle").addEventListener("click", event => {
    const preview = event.currentTarget;
    const nextForm = { ball: "pill", pill: "card", card: "ball" }[preview.dataset.form];
    const expanded = nextForm === "card";
    preview.dataset.form = nextForm;
    preview.setAttribute("aria-expanded", String(expanded));
    preview.querySelector(".preview-body").hidden = !expanded;
    preview.querySelector(".preview-actions").hidden = !expanded;
  });
  swatches.forEach(button => button.addEventListener("click", () => {
    style.color = Number(button.dataset.color);
    renderStyle();
    saveStyle();
  }));
  $("opacityRange").addEventListener("input", event => setOpacity(event.target.value));
  $("opacityRange").addEventListener("change", saveStyle);
  settings.forEach(button => button.addEventListener("click", () => {
    const key = button.dataset.setting;
    const value = button.getAttribute("aria-checked") !== "true";
    state.settings[key] = value;
    if (key in style) style[key] = value;
    call("setSetting", key, value);
    if (key === "lowDisturb") setOpacity(value ? 70 : 100);
    renderPreferences();
    renderStyle();
  }));

  window.__seransBack = back;
  window.__seransGoBack = back;
  window.__seransShowPage = target => navigate(typeof target === "number" ? pages[target] : target);
  window.__seransSetStatus = message => { state.status = message || ""; render(); };
  window.__seransRefreshStats = refresh;
  window.__seransSetTheme = theme => setTheme(theme, false);
  document.addEventListener("visibilitychange", () => {
    if (!document.hidden) refresh();
  });
  if ($("settingsHub")) {
    settingsHub = window.SeransSettingsHub.mount($("settingsHub"), {
      go: name => navigate(name, true), action: hubAction,
      displayPanel: $("settingsDisplayPanel"), aboutPanel: $("settingsAboutPanel"),
    });
  }
  if (!bridge) {
    try { state.theme = localStorage.getItem("serans_theme") || "night"; } catch { /* keep default */ }
  }
  model = read("getAnalysisConfig");
  tokenUsage = read("getTokenUsage");
  refresh();
  let savedLanguage;
  try { savedLanguage = localStorage.getItem("serans_lang"); } catch { /* use the default language */ }
  setLanguage(savedLanguage || (navigator.language.startsWith("en") ? "en" : "zh-CN"), false);
})();

