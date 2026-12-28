# auto-duet：Android Auto 上的 Duet 按鈕（雛形）

在車機點一下，手機就開啟 Claude Duet 的語音對話。App 本身不錄音、不連網，也沒有金鑰；說話的是您手機上的 Duet。只供個人側載使用，不上架。

> **目前驗證到哪裡**
> - 2026-12-28：Gradle 編譯與單元測試通過，裝到 Galaxy S23（Android 17）＋模擬車機（DHU）實測：按播放 → 手機開啟 Duet → 代按「與 Claude 交談」→ 開始聽，流程走通。
> - 代按服務一定要開，沒開時只會打開 Duet、不會開始聽。繁體中文介面的語音鈕叫「與 Claude 交談」，內建清單對得上，不必自行填入。
> - 同一天連做五次（從手機設定頁觸發、App 在背景）：五次都開始聽，從觸發到開始收音約 1.2 到 1.9 秒；在手機上結束後，車機狀態約 6 到 7 秒回到待機。稍早開啟代按服務後的第一次曾有按到語音鈕、卻 15 秒內沒偵測到收音，之後沒再重現。
> - Duet 開放的 `VOICE_COMMAND` 入口（耳機按鍵用）試過：只會打開 Duet，不會開始收音，不能取代代按。Duet 的頻道連結（`claude.ai/duet/chan_…`）可以直接開頻道，但畫面上找不到取得頻道編號的地方，所以切頻道仍用代按。
> - 還沒在實車上測：車上麥克風、喇叭、導航播報、方向盤按鍵。

## 開啟 Duet 的方式

在手機的「車上 Duet」畫面選一種，逐一測試後留下能用的。

| 方式 | 要不要換掉 Gemini | 根據 |
|---|---|---|
| 開啟 Duet，再代按語音鈕（預設） | 不用 | Duet 對話畫面有「Talk with Claude」圖示（TechPP 圖示說明）。中文按鈕名稱是推測，可自行填入 |
| Duet 入口／捷徑（有找到才會列出） | 不用 | 未知。App 會查手機上這版 Duet 實際開放了什麼 |
| 叫出預設助理 | 要，改成 Duet | Duet 可設為數位助理（TechPP）。叫出來的是語音還是文字畫面，沒有查到 |

- **背景限制**：從車機按下時 App 在背景，Android 官方文件列出的例外之一是「顯示在其他應用程式上層」權限，所以這項必開。
- **手機鎖定**：手機以 PIN、圖形或指紋鎖住時，App 不會硬闖，車機會顯示「手機鎖著」。請先解鎖手機；三星可在設定搜尋「Extend Unlock」，把 Touran 的藍牙加為信任的裝置，連著車時就不會重新上鎖。撿到手機又在車旁的人也能打開它，請自行斟酌。
- **代按服務**：是無障礙服務，設定檔限定只看得到 Duet。按下車機按鈕後最多 9 秒內按一次語音鈕；選了頻道時最多 13 秒，會先打開頻道清單切過去。只讀按鈕與頻道的名稱，不讀對話內容。

## 車機上的頻道快捷（選用）

Duet 用「頻道」分主題，每個頻道是一條持續的對話。在手機的「車上 Duet」第 4 段按「重新讀取頻道」，勾選要放上車機的頻道；車機清單就會在「和 Duet 說話」下面多出這幾項，點了會先切到那個頻道再開始聽。

- 比直接開始多兩三秒。找不到頻道時留在目前的頻道照樣開始聽，車機第二行會說明。
- 頻道名稱會顯示在車機螢幕上，同車的人看得到，所以只列勾選的。
- 清單只在按「重新讀取頻道」時更新，而且只讀得到頻道清單第一頁看得見的那幾個。
- 2026-12-28 用實機加模擬車機驗證：讀取頻道、勾選、從車機點頻道後切過去並按下語音鈕，都走通。
- 在手機上直接按 Duet 的「結束對話」時，車機約 5 秒後從「Duet 正在聽」回到待機（靠麥克風停止收音來判斷）；用車機的停止鍵結束是即時的。

---

## 編譯

需要 Android Studio（含 SDK）與 JDK 17 以上；版本沿用 auto-karaoke（AGP 9.1、Gradle 9.3.1、compileSdk 37），除了測試用的 JUnit，沒有其他相依套件。

最簡單的方式是用 Android Studio 開啟這個資料夾，它會自己建好 `local.properties`。用指令的話，先建一個 `local.properties`（不進版控），再編譯：

**Mac（終端機）**

```bash
echo "sdk.dir=$HOME/Library/Android/sdk" > local.properties
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
export PATH="$HOME/Library/Android/sdk/platform-tools:$PATH"
./gradlew testDebugUnitTest assembleDebug
```

**Windows（Git Bash）**

```bash
echo "sdk.dir=C:/Users/<你>/AppData/Local/Android/Sdk" > local.properties
export JAVA_HOME="/c/Program Files/Android/Android Studio/jbr"
./gradlew testDebugUnitTest assembleDebug
```

產出在 `app/build/outputs/apk/debug/app-debug.apk`。

---

## 第一段：在家測（手機＋DHU）

### 1. 安裝

手機打開 USB 偵錯並接上電腦，跟 auto-karaoke 一樣（Mac 與 Windows 相同）：

```bash
./gradlew installDebug
```

- 三星若擋下安裝，在設定搜尋「Auto Blocker」（自動封鎖）暫時關閉，裝完再開回來。
- 出現 `INSTALL_FAILED_UPDATE_INCOMPATIBLE`：手機上那份是別台電腦編的（簽章不同），先 `adb uninstall com.joechiboo.cardeduet` 再裝，權限要重開一次。

### 2. 手機設定

每項權限的用途、開不起來時怎麼辦、怎麼收回，另見 [docs/phone-permissions.md](docs/phone-permissions.md)。

打開「車上 Duet」：

1. 開啟 **「顯示在其他應用程式上層」**，允許「車上 Duet」。
2. 開啟無障礙設定，啟用 **「車上 Duet：代按語音鈕」**。
   若顯示「受限制的設定」：設定 → 應用程式 → 車上 Duet → 右上角 ⋮ → 允許受限制的設定，再試一次。
3. 先自己打開 Duet 說一句話再結束，確認麥克風權限已允許。

### 3. 先不接 DHU，單測手機

1. 在「開啟 Duet，再代按語音鈕」那列按 **「8 秒後測試」**，馬上回到桌面。
2. 8 秒後 Duet 應該自己打開並開始聽。
3. 沒按到語音鈕：回到「車上 Duet」，看「上次在 Duet 看到的按鈕」，把語音鈕的名稱填進去再測。
4. 若清單有「Duet 入口」或「Duet 捷徑」，也各測一次。
5. 按 **「複製報告」**，貼回給 Claude。

### 4. 接 DHU

1. Android Auto 設定 → ⋮ → 開發人員設定 → 確認 **「不明的來源」** 已勾（測卡拉 OK 時應該開過）。
2. Android Auto 設定 → **自訂啟動器**，勾選「車上 Duet」。
3. ⋮ → **啟動資訊娛樂主機伺服器**。
4. 電腦還沒裝 DHU 的話：Android Studio → **Tools → SDK Manager → SDK Tools** → 勾 **Android Auto Desktop Head Unit Emulator**。
5. 啟動 DHU：

   **Mac（終端機）**

   ```bash
   adb forward tcp:5277 tcp:5277
   cd ~/Library/Android/sdk/extras/google/auto
   chmod +x ./desktop-head-unit   # 第一次才需要
   ./desktop-head-unit
   ```

   **Windows（Git Bash）**

   ```bash
   adb forward tcp:5277 tcp:5277
   "$LOCALAPPDATA/Android/Sdk/extras/google/auto/desktop-head-unit.exe"
   ```

6. DHU 左下角應用程式格 → **車上 Duet** → **和 Duet 說話**，直接對著手機說話。DHU 的 `M` 鍵模擬的是方向盤語音鍵，會叫出車機原本的助理，這裡不要按。

| 項目 | 預期 |
|---|---|
| 點「和 Duet 說話」 | 先顯示「正在開啟 Duet」，再變成「Duet 正在聽」 |
| 說一句中文 | Duet 有回答，對話裡看得到那句話 |
| 按停止鍵 | 回到「和 Duet 說話」，Duet 不再收音 |
| 手機鎖住再點 | 顯示「手機鎖著」，不會有其他動作 |
| 連做五次 | 五次都能開始聽，才算過關 |

**這一段測不出來的**：Touran 的麥克風收不收得到、回答是否從車上喇叭播出、導航播報會不會互相蓋過、方向盤按鍵，以及開久了是否會斷。

---

## 第二段：停車測（Touran）

第一段過關後，下次開車前先停好車再測。

1. 解鎖手機、接上 USB，等 Android Auto 出現，並開一段導航。
2. 車機應用程式清單 → **車上 Duet** → **和 Duet 說話**，說「測試一，請回答收到」。
3. 聽回答是否從 **車上喇叭** 播出；再把手機放遠一點說第二句，看是不是由 **車上麥克風** 收音。
4. 等導航播報一次，說第三句。
5. 按停止鍵。看手機右上角的麥克風指示是否消失。
6. 剛接上車時若自動跳出「請再按一次播放鍵」，是正常的：App 會略過車機連線後的第一次自動播放。

過關條件：三句都正確、回答由車上喇叭播出、導航聽得見、停止後不再收音。沒過之前，行進間請不要使用。

---

## 復原

- **不想用了**：`adb uninstall com.joechiboo.cardeduet`，或在設定 → 應用程式移除。代按服務與上層顯示權限會一起消失。
- **改過預設助理**：「車上 Duet」→ 開啟預設助理設定 → 數位助理應用程式 → 改回 **Google**（Gemini）。找不到時在設定搜尋「數位助理」。改回後在車上說一次「Hey Google」確認。
- **只想停用代按**：在無障礙設定關閉「車上 Duet：代按語音鈕」。

## 疑難排解

- **車機顯示「手機不允許開啟畫面」**：上層顯示權限沒開。
- **顯示「Duet 已開啟，但沒有開始收音」**：有開 Duet，但沒按到語音鈕，見第一段第 3 步。
- **Android Auto 裡看不到 App**：確認「不明的來源」與自訂啟動器，再重開 Android Auto。圖示錯亂時 `adb shell am force-stop com.google.android.projection.gearhead`。
- **DHU 一直停在「Waiting for phone」**：DHU 要有自己的主控台視窗，從腳本或背景啟動時它一連上就會結束，手機端的伺服器之後就不再接連線。在通知列停止伺服器，再從 Android Auto 設定重新啟動；Windows 用 `Start-Process` 或直接點兩下開 DHU。
- **看 log**：`adb logcat -s CarDuet`

## 架構

| 檔案 | 職責 |
|---|---|
| `DuetMediaService` | 車機上的媒體 App：播放鍵＝開始，停止鍵＝結束 |
| `DuetCall` | 開始、結束與狀態 |
| `TriggerActivity` | 手機上看不見的中繼畫面，交棒給 Duet |
| `DuetTapService` | 選用：代按語音鈕、切換頻道、讀取頻道清單 |
| `DuetProbe` | 查這版 Duet 開放了哪些入口 |
| `MicTracker`、`LabelMatcher`、`Channels`、`CallState` | 純 Java 邏輯，有單元測試 |

結束語音是「盡力而為」：Duet 沒有公開的結束方式，App 會代按結束鈕，或短暫取得音訊焦點再回到桌面，之後檢查麥克風；還在收音時車機會顯示「Duet 可能還在聽」。

`tools/build-without-sdk.sh` 是給沒有 Android SDK 的 Ubuntu 用的替代編譯法：只用套件庫裡的開放原始碼工具，比 Android 6 新的幾個方法只借簽名（`tools/stubs/`）。平常用不到。

引用與授權見 [NOTICE.md](NOTICE.md)。
