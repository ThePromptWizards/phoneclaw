package com.example.universal

import org.mozilla.javascript.CompilerEnvirons
import org.mozilla.javascript.Context
import org.mozilla.javascript.EvaluatorException
import org.mozilla.javascript.Parser
import org.mozilla.javascript.ScriptableObject
import org.mozilla.javascript.ast.AstRoot
import org.mozilla.javascript.ast.FunctionCall
import org.mozilla.javascript.ast.FunctionNode
import org.mozilla.javascript.ast.Name
import org.mozilla.javascript.ast.VariableInitializer

/** Takes the script out of an AI answer, leaving out any thinking or chat around it. */
internal fun scriptIn(answer: String): String {
    val text = answer.substringAfterLast("</think>").trim()
    val fenced = Regex("```[\\w-]*[ \\t]*\\r?\\n(.*?)(?:```|\\z)", RegexOption.DOT_MATCHES_ALL).find(text)
    val script = when {
        fenced != null -> fenced.groupValues[1]
        scriptProblem(text) == null -> text
        else -> text.lines().filter { line -> line.any { it in "(){}[];" } }.joinToString("\n").ifEmpty { text }
    }
    // The script engine accepts "let" in a for loop but not "const".
    return script.trim().replace(Regex("\\bfor\\s*\\(\\s*const\\b"), "for (let")
}

/** Why a script can't run, or null if it can. Checked first, so a bad script never gets halfway through a task. */
internal fun scriptProblem(script: String): String? {
    val context = Context.enter()
    try {
        context.optimizationLevel = -1
        context.languageVersion = Context.VERSION_ES6
        val root: AstRoot = try {
            Parser(CompilerEnvirons().apply { initFromContext(context) }).parse(script, "script", 1)
        } catch (e: EvaluatorException) {
            return "${e.details()} on line ${e.lineNumber()}"
        }
        val called = linkedSetOf<String>()
        val defined = hashSetOf<String>()
        root.visit { node ->
            when (node) {
                is FunctionCall -> (node.target as? Name)?.let { called += it.identifier }
                is FunctionNode -> {
                    defined += node.name
                    node.params.forEach { (it as? Name)?.let { name -> defined += name.identifier } }
                }
                is VariableInitializer -> (node.target as? Name)?.let { defined += it.identifier }
            }
            true
        }
        val scope = context.initStandardObjects()
        context.evaluateString(scope, scriptFunctions, "functions", 1, null)
        val missing = called.filter { it !in defined && !ScriptableObject.hasProperty(scope, it) }
        return if (missing.isEmpty()) null else "there is no function called ${missing.joinToString()}"
    } finally {
        Context.exit()
    }
}

/** Everything a script can call. */
internal val scriptFunctions = """
// Core functions
function speakText(text) { Android.speakText(text); }
function delay(ms) { Android.delay(ms); }

// Scheduling functions
function schedule(task, cronExpression) { Android.schedule(task, cronExpression); }
function clearSchedule() { Android.clearSchedule(); }

//Automation functions 
function magicClicker(description) { return Android.magicClicker(description); }
function openApp(name) { return Android.openApp(name); }
var console = { log: function () {}, warn: function () {}, error: function () {} };
function magicScraper(description){ return Android.magicScraper(description)}

function sendAgentEmail(to, subject, message) {
Android.sendAgentEmail(to, subject, message); 
}


// Safe number conversion functions
function safeInt(value, defaultVal) {
    if (value == null || value === undefined) return defaultVal || 0;
    if (typeof value === 'number') {
        if (isNaN(value) || !isFinite(value)) {
            Android.logWarning("JavaScript", "safeInt: Invalid number " + value);
            return defaultVal || 0;
        }
        return Math.floor(value);
    }
    if (typeof value === 'string') {
        var parsed = parseInt(value);
        if (isNaN(parsed)) {
            Android.logWarning("JavaScript", "safeInt: Cannot parse '" + value + "'");
            return defaultVal || 0;
        }
        return parsed;
    }
    Android.logWarning("JavaScript", "safeInt: Unknown type for " + value);
    return defaultVal || 0;
}

function safeFloat(value, defaultVal) {
    if (value == null || value === undefined) return defaultVal || 0.0;
    if (typeof value === 'number') {
        if (isNaN(value) || !isFinite(value)) {
            Android.logWarning("JavaScript", "safeFloat: Invalid number " + value);
            return defaultVal || 0.0;
        }
        return value;
    }
    if (typeof value === 'string') {
        var parsed = parseFloat(value);
        if (isNaN(parsed)) {
            Android.logWarning("JavaScript", "safeFloat: Cannot parse '" + value + "'");
            return defaultVal || 0.0;
        }
        return parsed;
    }
    Android.logWarning("JavaScript", "safeFloat: Unknown type for " + value);
    return defaultVal || 0.0;
}

// SharedPreferences helper object
function getSharedPreferences(name, mode) {
    return {
        getString: function(key, defaultValue) {
            return Android.getStringFromPrefs(name, key, defaultValue || "");
        },
        putString: function(key, value) {
            return Android.setStringToPrefs(name, key, value);
        },
        getInt: function(key, defaultValue) {
            return Android.getIntFromPrefs(name, key, defaultValue || 0);
        },
        putInt: function(key, value) {
            return Android.setIntToPrefs(name, key, value);
        },
        putLong: function(key, value) {
            return Android.setLongToPrefs(name, key, value);
        },
        getFloat: function(key, defaultValue) {
            return Android.getFloatFromPrefs(name, key, defaultValue || 0.0);
        },
        putFloat: function(key, value) {
            return Android.setFloatToPrefs(name, key, value);
        },
        getBoolean: function(key, defaultValue) {
            return Android.getBooleanFromPrefs(name, key, defaultValue || false);
        },
        putBoolean: function(key, value) {
            return Android.setBooleanToPrefs(name, key, value);
        },
        edit: function() {
            return this; // Return self for chaining
        },
        apply: function() {
            // No-op since we apply immediately in the individual methods
        },
        commit: function() {
            // No-op since we apply immediately in the individual methods
            return true;
        }
    };
}
// App launching
function launchTikTok() { Android.launchTikTok(); }
function launchYouTube() { Android.launchYouTube(); }
function launchInstagram() { Android.launchInstagram(); }
function launchTwitter() { Android.launchTwitter(); }
function launchReddit() { Android.launchReddit(); }
function launchMedium() { Android.launchMedium(); }
function launchTelegram() { Android.launchTelegram(); }
function launchWhatsApp() { Android.launchWhatsApp(); }
function launchSnapchat() { Android.launchSnapchat(); }
function launchLinkedIn() { Android.launchLinkedIn(); }
function launchPinterest() { Android.launchPinterest(); }
function launchTwitch() { Android.launchTwitch(); }
function launchDiscord() { Android.launchDiscord(); }
function launchSpotify() { Android.launchSpotify(); }
function launchNetflix() { Android.launchNetflix(); }
function launchGmail() { Android.launchGmail(); }
function sendEmail(to, subject, body) { Android.sendEmail(to, subject, body); }
function findNodeByClassNameAndIndex(className, index) {
    return Android.findNodeByClassNameAndIndex(className, safeInt(index, 0));
}



function performNodeClick(node) {
    Android.performNodeClick(node);
}

function isTextPresentOnScreen(text) {
    return Android.isTextPresentOnScreen(text);
}
   function handleTikTokStartupScreens() {
    return Android.handleTikTokStartupScreens();
}

function getContentDescriptionForNodeContaining(text) {
    return Android.getContentDescriptionForNodeContaining(text);
}

// Data fetching functions handleTikTokStartupScreens
function fetchAgentAccounts() {
    return Android.fetchAgentAccounts();
}

// String utility functions
function replaceAll(str, searchValue, replaceValue) {
    return Android.replaceAll(str, searchValue, replaceValue);
}
function fetchAgentServer() {
    return Android.fetchAgentServer();
}

function fetchAgentAccountsYoutube() {
    return Android.fetchAgentAccountsYoutube();
}

function fetchAgentServerYoutube() {
    return Android.fetchAgentServerYoutube();
}

function fetchAgentAccountsTwitter() {
    return Android.fetchAgentAccountsTwitter();
}
function fetchAgentAccountsInstagram() {
    return Android.fetchAgentAccountsInstagram();
}

function fetchAgentServerInstagram() {
    return Android.fetchAgentServerInstagram();
}

function checkAgentAccountsInstagram(account) {
    Android.checkAgentAccountsInstagram(account);
}

function doFullUploadSequenceInstagram(caption, email, randomAccount, server) {
    Android.doFullUploadSequenceInstagram(caption, email, randomAccount, server);
}

function launchInstagram() {
    Android.launchInstagram();
}
function fetchAgentServerTwitter() {
    return Android.fetchAgentAccountsTwitter();
}

function fetchTodaysVideoSync(email, server) {
    return Android.fetchTodaysVideoSync(email, server);
}

function fetchBio(email, server) {
    return Android.fetchBio(email, server);
}

function fetchBlogPost(caption, username) {
    return Android.fetchBlogPost(caption, username);
}

function fetchSearch(caption, username) {
    return Android.fetchSearch(caption, username);
}
function getAutoCommentCampaignForServer(email, serverId) {
return Android.getAutoCommentCampaignForServer(email, serverId);
}

function fetchReply(postText, username) {
    return Android.fetchReply(postText, username);
}

// File and upload functions
function downloadVideo(url, filename) {
    return Android.downloadVideo(url, filename);
}

function downloadProfileImage(email, server) {
    return Android.downloadProfileImage(email, server);
}

function downloadRandomBrandAssets(email, server) {
    Android.downloadRandomBrandAssets(email, server);
}

function doFullUploadSequence(caption, email, randomAccount, server) {
    Android.doFullUploadSequence(caption, email, randomAccount, server);
}

function doFullUploadSequenceYoutube(caption, email, server) {
    Android.doFullUploadSequenceYoutube(caption, email, server);
}

function doFullUploadSequenceTwitter(caption, email, server) {
    Android.doFullUploadSequenceTwitter(caption, email, server);
}

function markVideoAsPosted(email, key) {
    Android.markVideoAsPosted(email, key);
}
   function clickVideoUploadButton() {
    Android.clickVideoUploadButton();
}
function takeScreenshotAndUploadToLogs(email, prefix, server) {
    Android.takeScreenshotAndUploadToLogs(email, prefix, server);
}
 function clickElementByArea(area) {
    Android.clickElementByArea(area);
}  
     function simulateType(id, text) {
    Android.simulateType(id, text);
}
   function split(str, delimiter) {
    return Android.split(str, delimiter);
}


            function clickElementByViewId(id) {
    Android.clickElementByViewId(id);
}
function checkAgentAccounts(account) {
    Android.checkAgentAccounts(account);
}

function checkAgentAccountsYoutube(account) {
    Android.checkAgentAccountsYoutube(account);
}

function checkAgentAccountsTwitter(account) {
    Android.checkAgentAccountsTwitter(account);
}

// Logging
function logInfo(tag, message) {
    Android.logInfo(tag, message);
}

function logWarning(tag, message) {
    Android.logWarning(tag, message);
}

// System settings
function openWiFiSettings() { Android.openWiFiSettings(); }
function openBluetoothSettings() { Android.openBluetoothSettings(); }
function openLocationSettings() { Android.openLocationSettings(); }
function openBatterySettings() { Android.openBatterySettings(); }
function openDisplaySettings() { Android.openDisplaySettings(); }
function openSoundSettings() { Android.openSoundSettings(); }
function openStorageSettings() { Android.openStorageSettings(); }
function openPrivacySettings() { Android.openPrivacySettings(); }
function openSecuritySettings() { Android.openSecuritySettings(); }
function openDeveloperOptions() { Android.openDeveloperOptions(); }

// System controls
function toggleWiFi(enable) { Android.toggleWiFi(enable); }
function toggleBluetooth(enable) { Android.toggleBluetooth(enable); }
function toggleLocationServices(enable) { Android.toggleLocationServices(enable); }
function toggleAirplaneMode(enable) { Android.toggleAirplaneMode(enable); }
function toggleAutoRotate(enable) { Android.toggleAutoRotate(enable); }
function toggleDoNotDisturb(enable) { Android.toggleDoNotDisturb(enable); }
function setBrightness(level) { Android.setBrightness(level); }
function setVolume(type, level) { Android.setVolume(type, level); }
function lockScreen() { Android.lockScreen(); }
function vibrate(ms) { Android.vibrate(ms); }

// Communication
function makePhoneCall(number) { Android.makePhoneCall(number); }
function sendSMS(number, message) { Android.sendSMS(number, message); }
function openDialer() { Android.openDialer(); }
function openContacts() { Android.openContacts(); }
function openMessages() { Android.openMessages(); }
function openGmail() { Android.openGmail(); }
function composeEmail(to, subject, body) { Android.composeEmail(to, subject, body); }

// File & Media
function openFileManager() { Android.openFileManager(); }
function openGallery() { Android.openGallery(); }
function openCamera() { Android.openCamera(); }
function takePhoto() { Android.takePhoto(); }
function openMusicPlayer() { Android.openMusicPlayer(); }
function playMusic(path) { Android.playMusic(path); }
function pauseMusic() { Android.pauseMusic(); }
function stopMusic() { Android.stopMusic(); }

// Navigation
function openGoogleMaps() { Android.openGoogleMaps(); }
function navigateToAddress(address) { Android.navigateToAddress(address); }
function searchNearby(query) { Android.searchNearby(query); }
function getCurrentLocation() { return Android.getCurrentLocation(); }
function openUber() { Android.openUber(); }
function openLyft() { Android.openLyft(); }

// Hardware
function toggleFlashlight(enable) { Android.toggleFlashlight(enable); }
function takeFrontCamera() { Android.takeFrontCamera(); }
function takeBackCamera() { Android.takeBackCamera(); }
function recordAudio(duration) { Android.recordAudio(duration); }

// App management
function openPlayStore() { Android.openPlayStore(); }
function searchPlayStore(query) { Android.searchPlayStore(query); }
function openAppInfo(pkg) { Android.openAppInfo(pkg); }
function forceStopApp(pkg) { Android.forceStopApp(pkg); }
function clearAppCache(pkg) { Android.clearAppCache(pkg); }

// Security
function generateQRCode(data) { Android.generateQRCode(data); }
function scanQRCode() { return Android.scanQRCode(); }
function enableScreenLock(type, password) { Android.enableScreenLock(type, password); }

// Network
function connectToWiFi(ssid, password) { Android.connectToWiFi(ssid, password); }
function disconnectFromWiFi() { Android.disconnectFromWiFi(); }
function checkInternetConnection() { return Android.checkInternetConnection(); }
function enableMobileData(enable) { Android.enableMobileData(enable); }
function switchToMobileData() { Android.switchToMobileData(); }
function switchToWiFi() { Android.switchToWiFi(); }

// Accessibility & UI
function enableTalkBack(enable) { Android.enableTalkBack(enable); }
function increaseFontSize() { Android.increaseFontSize(); }
function decreaseFontSize() { Android.decreaseFontSize(); }
function enableHighContrast(enable) { Android.enableHighContrast(enable); }
function findElementByText(text) { return Android.findElementByText(text); }
function waitForElement(text, timeout) { return Android.waitForElement(text, timeout); }
function scrollUntilFound(text) { return Android.scrollUntilFound(text); }
function swipeLeft() { Android.swipeLeft(); }
function swipeRight() { Android.swipeRight(); }
function swipeUp() { Android.swipeUp(); }
function swipeDown() { Android.swipeDown(); }
function longPress(x, y) { Android.longPress(x, y); }
function doubleClick(x, y) { Android.doubleClick(x, y); }

// Productivity
function openCalendar() { Android.openCalendar(); }
function createEvent(title, date, time) { Android.createEvent(title, date, time); }
function setAlarm(hour, minute, label) { Android.setAlarm(hour, minute, label); }
function setTimer(minutes) { Android.setTimer(minutes); }
function openClock() { Android.openClock(); }
function openNotes() { Android.openNotes(); }
function createNote(title, content) { Android.createNote(title, content); }
function openGoogleDocs() { Android.openGoogleDocs(); }

// Shopping & Finance
function openAmazon() { Android.openAmazon(); }
function searchProduct(query) { Android.searchProduct(query); }
function openBankingApp(name) { Android.openBankingApp(name); }
function openPaymentApp(name) { Android.openPaymentApp(name); }

// Advanced automation
function extractTextFromImage(path) { return Android.extractTextFromImage(path); }
function translateText(text, lang) { return Android.translateText(text, lang); }
function summarizeText(text) { return Android.summarizeText(text); }
function generateResponse(prompt) { return Android.generateResponse(prompt); }

// Device monitoring
function getBatteryLevel() { return Android.getBatteryLevel(); }
function getMemoryUsage() { return Android.getMemoryUsage(); }
function getStorageSpace() { return Android.getStorageSpace(); }
function getRunningApps() { return Android.getRunningApps(); }
function getInstalledApps() { return Android.getInstalledApps(); }

// Context-aware
function analyzeCurrentScreen() { return Android.analyzeCurrentScreen(); }
function detectCurrentApp() { return Android.detectCurrentApp(); }
function getScreenText() { return Android.getScreenText(); }
function findClickableElements() { return Android.findClickableElements(); }
function suggestNextAction() { return Android.suggestNextAction(); }


   function clickVideoUploadButton() {
    Android.clickVideoUploadButton();
}
     function clickFirstSong() {
    Android.clickFirstSong();
}
   function clickAddSound() {
    Android.clickAddSound();
}

// Original core functions
function simulateClick(x, y) { Android.simulateClick(x, y); }
function clickNodesByContentDescription(desc) { Android.clickNodesByContentDescription(desc); }
function simulateTypeInFirstEditableField(text) { Android.simulateTypeInFirstEditableField(text); }
function simulateTypeInSecondEditableField(text) { Android.simulateTypeInSecondEditableField(text); }
function pressEnterKey() { Android.pressEnterKey(); }
function simulateScrollToBottom() { Android.simulateScrollToBottom(); }
                function simulateScrollToBottomX(X) { Android.simulateScrollToBottomX(X); }

function simulateScrollToTop() { Android.simulateScrollToTop(); }
function isTextPresentOnScreen(text) { return Android.isTextPresentOnScreen(text); }

function simulateTypeByClass(className, text) {
    Android.simulateTypeByClass(className, text);
}
  function check2FA() {
    Android.check2FA();
}
    
function simulateDeleteByClass(className) {
    Android.simulateDeleteByClass(className);
}
function typeOne(text) { Android.simulateTypeInFirstEditableField(text); }
function typeTwo(text) { Android.simulateTypeInSecondEditableField(text); }
""".trimIndent()
