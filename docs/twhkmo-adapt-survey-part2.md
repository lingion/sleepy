# 台灣 / 香港 / 澳門高校教務適配調研 — 第二階段（2026-12-25 23:4x CST）

> 承接 [`docs/twhkmo-adapt-survey.md`](twhkmo-adapt-survey.md)（第一階段，旗艦校抽樣）。本階段按用户要求做了三件事：①把第一階段引用的證據原文落實到可核對的文件/行號；②用可複現腳本對台 149 / 港 22 / 澳 10 共 181 所學校的**官方名錄主頁做了 100% 覆蓋**的入口信號掃描（不再是旗艦校抽樣）；③對掃描命中的候選逐一發起只讀驗證請求，解析真實登入表單字段，區分「無開源適配器」與「無教務入口」。**本階段仍未修改 `schools.json`/`official_schools.json`/任何解析器代碼，已移植學校數維持 0**，原因見第 6 節。

## 1. 第一階段證據原文核對（回應用户要求①）

### 1.1 倉庫準入門檻原文

`docs/catalog/README.md` 開頭原文（逐字引用，未改寫）：

> 目錄收錄與教務導入是兩個獨立口徑。舊 350 個導入配置保留其既有實測證據；若發現確證錯配，所有配置均須糾正或停用；**新增條目只有當前公開頁面具備教務入口證據、且解析器候選合理時才列為"待驗證，可嘗試"。未進行帳戶登錄或真實課表導入，新增條目均不標為已支持。**

"準入限制" 節原文：

> 公開頁面探測日期為 2026-10-14，不採集憑據，不登錄。HTTP 200 僅說明頁面可讀，不能說明導入成功。403、412、超時、私網/VPN 等保持待適配，不據此聲稱學校關閉。

"用戶體驗：學校選擇只展示可嘗試條目" 節原文：

> 生成 `schools.json` 時會剔除缺少教務入口的待適配條目。學校選擇頁只展示有入口的學校，待驗證項需確認後嘗試導入。

結論：任何新增候選要進入 `schools.json` 並在 App 裡對用戶可見，門檻是「公開頁面教務入口證據 + 解析器候選」，且狀態只能是 `unverified`（`enableFetch=false`），不能是 `supported`——這點本階段的新發現（第 3、4 節）依然遵守，沒有任何學校被標記為可用。

### 1.2 TYPE_CITYU / TYPE_UIC 代碼映射（回應用户要求①）——重要修正

第一階段報告裡把 CityU / UIC 稱為"已有可用協議"，**這個表述不準確，本階段予以修正**：

| 項目 | 位置 | 內容 |
|---|---|---|
| 協議常量 | `app/src/main/java/com/lingion/sleepy/data/jw/JwProtocol.kt:198-199` | `TYPE_UIC = "uic"`、`TYPE_CITYU = "cityu"` |
| 解析器註冊 | `JwParserRegistry.kt:258-259` | 兩者都路由到 `JwUndergradSchoolParser(html, protocol)` |
| 解析實現 | `JwUndergradSchoolParser.kt` `parseUic()` / `parseCityu()` | UIC 讀取 `#mytimetable` 表格 + `.tablestyle-2` 教師對照表；CityU 讀取 `.ctt-matrix` 表格，按 `rowspan` 處理跨節課 |
| 學校目錄狀態 | `app/src/main/assets/schools.json`（如：UIC 行 4761-4768；CityU 行 5124-5132、26497-26519） | **全部三條 CityU/UIC 記錄的 `status` 都是 `"unverified"`，`enableFetch` 都是 `false`** |
| CityU 入口 URL | 同上 | `https://banweb.cityu.edu.hk/pls/PROD/hwsstmtbl_matrix_cityu.Show`（PeopleSoft/Banner 式課表矩陣頁） |
| UIC 入口 URL | 同上 | `https://mis.uic.edu.hk` |

準確表述應為：**Sleepy 代碼庫裡已經有人寫好了 CityU 和 UIC 的 HTML 解析器（說明過去有人做過逆向），但這兩個協議在 `schools.json` 裡的導入狀態仍是"未驗證、已停用抓取"，不是"已確認可用"**。沒有證據（issue、commit message、`school_url_evidence.json`）顯示這兩個解析器曾被真實賬號驗證通過。這與港澳台"0 所已驗證學校"的結論一致，只是解析器代碼本身已經存在，省去了從零寫解析器的工作量——如果將來有 CityU 或 UIC 的真實賬號可以測試，驗證成本遠低於全新學校。

### 1.3 HKU / CUHK / HKUST 三個"需改造"候選的完整證據（回應用户要求①）

| 學校 | 倉庫 | 許可證 | 實際數據來源 | 為什麼不能直接複用 |
|---|---|---|---|---|
| 香港大學 HKU | [GarytheNoob/hku-timetable-exporter](https://github.com/GarytheNoob/hku-timetable-exporter) | MIT（README 明示 `## License / MIT`） | 用戶在瀏覽器里登錄 HKU Portal → SIS → `Timetable/My weekly schedule/List View` 頁面，Chrome 擴展通過**讀取已登錄頁面的 DOM** 截取數據，不發起任何網絡請求 | 架構是瀏覽器擴展：運行時依賴 Chrome Extension API 讀取當前標籤頁 DOM，沒有獨立的 HTTP 請求 + HTML 解析流程可以剝離複用；要搬進 Sleepy（Android/Kotlin，`JwParserRegistry` 是純 HTTP+Jsoup 解析），必須先搞清楚 HKU SIS 的會話能否脫離瀏覽器用純 HTTP 重放（Cookie、CSRF、SSO 票據鏈），這一步沒有真實賬號測試無法確認 |
| 香港科技大學 HKUST(含廣州) | [YelloooBlue/HKUST-iCalendar](https://github.com/YelloooBlue/HKUST-iCalendar) | Apache-2.0 | README 只給了一個線上轉換器入口 `https://hkust.fun`，倉庫本體是前端轉換邏輯；未在 README 中說明其轉換器是要求用戶**手動粘貼**已登錄頁面的 HTML/文本，還是程序本身發起已認證請求（本輪未繼續深挖其源碼細節以核實） | 即使是純前端轉換邏輯，"數據怎麼從 SIS 進到轉換器"這一步的機制未經本輪確認；且該項目核心是"轉換"而非"抓取"，複用價值主要在輸出格式而非抓取協議 |
| 香港中文大學 CUHK | [TOHgoto/cuhk-timetable-exporter](https://github.com/TOHgoto/cuhk-timetable-exporter) | MIT | 兩種模式：**方式 A** 訪問公開 Teaching Timetable 頁面（需驗證碼，但不需要 CUSIS 賬號——這是查全校課程，不是個人課表）；**方式 B** 用 Selenium 驅動本機 Chrome 登錄 CUSIS（PeopleSoft Campus Solutions）取 "My Weekly Schedule"，逐週遍歷整學期 | 方式 A 不是個人課表，不滿足"登錄後拉取個人已選課表"的目標；方式 B 架構是 Selenium 瀏覽器自動化，依賴本機 Chrome + CUSIS 的登錄 UI 操作序列，不是一個可以用 HTTP 客戶端重放的協議——而且 README 自己承認"登入過程完全在本地瀏覽器進行"，這恰好證明作者也沒有找到能繞過瀏覽器直接用 HTTP 重放 CUSIS 會話的方法 |

## 2. 第二階段方法論：100% 覆蓋的主頁入口信號掃描（回應用户要求②）

第一階段的問題被用户準確指出：149 台 + 22 港只抽樣了約 10 所"旗艦校"，不能代表全量結論。第二階段改為**可複現腳本掃描全部 181 所官方名錄學校**：

1. **數據來源**：直接讀取倉庫自己的 `scripts/data/official_schools.json`（3,377 條官方記錄，過濾 `region` 為 `taiwan`/`hongkong`/`macau`，共 181 條），其中 **181 條里有 180 條已經帶有 `homepage_url` 字段**（倉庫自己此前已經填好，只有香港"明德學院"缺失）。這免去了重新去官網搜索主頁地址的工作。
2. **第一遍：只讀主頁信號掃描**（腳本：`.research/probe_homepages.py`）——對 181 所學校的 `homepage_url` 逐一發 HTTP GET（不登錄、不提交任何表單、只讀首頁 HTML），抽取頁面所有 `<a href>` 鏈接，用一組英中繁簡關鍵詞（`portal/sso/cas/ais/sis/estudent/jw/教務/選課/課表/...`）做匹配。為避免"academics 導航頁"之類的誤判，對 `sis/sso/cas/ais/portal/estudent/cusis/intranet/jw/eservice` 這批詞**強制要求它們出現在鏈接的主機名（hostname）里**（即必須是 `portal.xxx.edu.tw` 這種子域名形式），不接受"路徑裡包含這幾個字母"的弱匹配；同時過濾掉 Facebook/Instagram/微博/快手等社交媒體鏈接導致的誤判噪聲。
3. **第二遍：候選逐一核實**（腳本：`.research/verify_portal_hits.py`）——對第一遍篩出的所有主機名級命中（去重後共 50 個唯一 URL：台 44、港 4、澳 2），逐一發起只讀 GET 請求到候選 URL 本身，檢查：是否為政府/教青局共享平台域名（`*.gov.mo`/`*.gov.hk`，命中即直接排除，不算學校自有系統）；頁面是否含 `type="password"` 登錄表單；是否出現"學生/學生/student/課表/选课/schedule/welcome-to-student"等個人服務語境詞；是否出現"教職員/員工/staff only"等員工專用語境詞。
4. **第三遍（人工抽樣深挖，非全量）**：對第二遍分類為"疑似真實候選"的學校里挑選架構多樣性最大的 8+3 所，直接讀取登錄表單的 `<input name>` 字段、`<form action>`、是否有驗證碼 `<img>`，人工判讀認證技術棧（經典 ASP.NET WebForms 回傳式登錄 / 簡單表單登錄 / Microsoft ADFS SAML 聯邦登錄 / 是否強制圖形驗證碼）。

**覆蓋率聲明**：第 2 步對 181/181 所學校的主頁發起了讀取（部分因證書錯誤、404、超時未能成功讀取，詳見下表，但"嘗試覆蓋"是 100%，不是抽樣）；第 3 步對所有命中的 50 個候選 URL 都發起了驗證請求；第 4 步只人工深挖了 11 所代表性學校的登錄表單字段，**不是對全部候選的逐一人工核實**——這是本輪仍然存在的覆蓋邊界，不假裝已經做完。所有原始結果保存在 `.research/twhkmo_probe_results.json`、`.research/twhkmo_verified_candidates.json`、`.research/full_host_token_list.txt`（本機 scratch 工作區內，未提交進 git，避免把大量候選 URL 噪聲提交進倉庫歷史；如需我可以把篩選後的乾淨結果整理進本文檔或單獨的 fixture）。

## 3. 主頁信號掃描結果統計（全量 181 所，而非抽樣）

| 地區 | 官方名錄學校數 | 成功讀取主頁 | 主機名級命中（portal./sso./sis./ais./cas. 等子域名） | 命中率 |
|---|---|---|---|---|
| 台灣 | 149 | ~130（14 個 404、9 個超時、3 個證書錯誤等讀取失敗） | **30 所** | 20.1% |
| 香港 | 22 | ~18（1 無主頁地址、2 個 403、2 個超時） | **4 所** | 18.2% |
| 澳門 | 10 | 8（2 個證書/服務端錯誤） | 2 所（**驗證後確認都是教青局 DSEDJ 統一政府入口鏈接，不是學校自有系統，予以排除**） | **0%（排除後）** |

**這直接推翻了第一階段"港澳台基本沒有公開教務入口"的印象性結論**——那是旗艦校抽樣的偏差：旗艦校（台大/港大/科大等）確實多數用的是大型 ERP/SIS（PeopleSoft、Banner 等）且常綁定瀏覽器/聯邦登錄，但**大量中小型台灣科技大學/專科學校、以及香港的幾所非旗艦院校，直接在首頁暴露了自建的 `portal.`/`sso.` 子域名**，架構往往是經典 Web 表單登錄，和 Sleepy 現有的 HTTP+Jsoup 解析架構更接近。澳門的"無公開入口"結論在深挖後依然成立——10 所里 0 所在首頁暴露學校自有教務入口，之前發現的 2 個"命中"核實後都是政府教育局的統一入口頁面鏈接，不是學校系統。

## 4. 登錄表單人工核實結果（区分"無開源實現"≠"無教務入口"，回應用户要求③）

對 11 所代表性學校直接拉取登錄頁 HTML 並解析表單字段（只讀 GET，未提交任何用戶名密碼）：

| 學校 | 候選 URL | 認證技術棧 | 驗證碼 | 分類 |
|---|---|---|---|---|
| 國立中山大學 NSYSU | `sso.nsysu.edu.tw` | 自建簡單表單（`user`/`password`/`anscheck`/`remember_chkbox`） | 頁面未見驗證碼字段 | **無開源實現，但有合法登錄入口，架構簡單——高優先候選** |
| 國立暨南國際大學 NCNU | `sso.ncnu.edu.tw/login` | Laravel 風格（`_token`/`uid`/`password`/`remember`） | 頁面未見驗證碼字段 | **無開源實現，但有合法登錄入口——高優先候選** |
| 南亞技術學院 Nanya | `portal.nanya.edu.tw/login.aspx` | 經典 ASP.NET WebForms（`__VIEWSTATE`/`TextBox1`/`TextBox2`） | 未見明顯驗證碼 | **無開源實現，架構與 Sleepy 已支持的多所大陸 ASP 老系統同構——高優先候選** |
| 樹人醫護管理專科學校 | `sso.szmc.edu.tw/userLogin/login.aspx` | 經典 ASP.NET WebForms（`uLoginID`/`uPassword`/`uAuthorizationCodeInput`） | 字段名暗示可能有"授權碼"選項，需進一步確認是否強制 | **無開源實現，架構可行，但需先確認授權碼是否強制——中優先候選** |
| 國立臺中科技大學 NUTC | `sso.nutc.edu.tw/ePortal/` | 經典 ASP.NET WebForms（`ctl00$ContentPlaceHolder1$Account/Password`） | 未見明顯驗證碼 | **無開源實現——中優先候選** |
| 弘光科技大學 | `sso-portal.hk.edu.tw/Auth/Login` | 現代 ASP.NET Core MVC（`account`/`password`/`captcha`/`__RequestVerificationToken`） | **明確要求圖形驗證碼**（字段名 `captcha`） | **有登錄入口，但強制驗證碼——按第 5 條鐵律不得繞過，此校暫不可自動化導入，只能停留在"已知入口，技術受阻"** |
| 國立勤益科技大學 NCUT | `sso.ncut.edu.tw` | 自建表單 + **已確認的圖形驗證碼接口**（`/login_page.php?action=getCode`） | **確認強制驗證碼** | **同上，技術受阻，不可繞過** |
| 黎明技術學院 | `sso.lit.edu.tw` 系列 | 命中的具體 URL（`sso1.lit.edu.tw/RuleWeb/Rule_all`）其實是規章頁面，不是登錄頁本身；真正的登錄根路徑 `sso.lit.edu.tw` 本輪請求失敗 | 未知 | **信號存在但本輪未能定位到真正的登錄頁，需要重新核實** |
| 香港中文大學 CUHK | `portal.cuhk.edu.hk` | 檢測到 **ADFS**（Microsoft Active Directory Federation Services / SAML） | 聯邦登錄下驗證碼由微軟/CUHK IdP 側控制，未知 | 這是 CUHK 的"統一入口"，不等於 CUSIS 課表系統；真正個人課表仍在 CUSIS（PeopleSoft），兩者是分離系統——**此信號對課表適配沒有直接幫助，不提高 CUHK 的可行性評級** |
| 耀中幼教學院 YCCECE | `portal.yccece.edu.hk/YCCECE-Portal/welcome-to-student` | 點擊後實際跳轉到 `sts.yccece.edu.hk/adfs/ls/?SAMLRequest=...`，確認是 **Microsoft ADFS SAML 聯邦登錄** | 聯邦登錄下未知 | **有明確的"歡迎學生"入口，但認證機制是 SAML 聯邦登錄，不是 Sleepy 現有 HTTP 表單抓取能直接處理的協議——需要新架構分支** |
| 港專學院 HKCT / 香港教育大學 EdUHK | `portal.hkct.edu.hk` / `myportal.eduhk.hk` | 首頁初始 HTML 幾乎為空（怀疑是前端 SPA，內容由 JavaScript 渲染） | 未知 | **純文本 HTTP 請求看不到真實登錄表單，需要帶 JS 執行的瀏覽器環境才能繼續核實，本輪的只讀 HTTP 方法在此失效** |

**回應用户要求③的核心結論**：NSYSU、NCNU、南亞技術學院、樹人醫專、臺中科大這 5 所是明確的"**無開源實現，但有合法登錄入口，且認證技術棧和 Sleepy 現有 HTTP+表單解析架構兼容**"案例——`無開源 GitHub 適配器` 不等於 `學校沒有可用教務接口`，這個區分現在有具體學校和具體登錄表單字段作為證據，不是泛泛而談。同時弘光科大、勤益科大是"有入口但驗證碼擋住自動化"的反例，CUHK/YCCECE/HKCT/EdUHK 是"入口存在但認證架構（ADFS 聯邦/JS-SPA）超出當前方法能核實範圍"的反例——三種反例也需要如實區分，不能都歸為"可行"。

## 5. 通用 HTTP/CAS/SSO 適配層技術評估（回應用户要求③）

現有 `JwParserRegistry`/`JwProtocol` 架構的假設是：HTTP 請求 + Cookie 會話 + Jsoup 解析服務端渲染的 HTML，不依賴 JS 執行、不依賴瀏覽器。本輪發現可以分三類評估：

1. **經典 ASP.NET WebForms 回傳式登錄**（NUTC、Nanya、樹人醫專等）：這類系統的認證流程是"GET 登錄頁 → 提取 `__VIEWSTATE`/`__EVENTVALIDATION` 隱藏字段 → POST 用戶名密碼 + 隱藏字段 → 服務端返回帶會話 Cookie 的重定向"。**這和 Sleepy 現有架構完全兼容**——如果現有代碼庫已經有解析大陸同類老式 ASP.NET 教務系統的登錄邏輯（強智/正方部分老版本就是這個模式，需要在代碼里確認是否已有複用的"提取 VIEWSTATE + 表單 POST"工具函數），新增這幾所學校的工作量主要是"登錄 POST 參數 + 登錄後課表頁面 URL/解析規則"，不需要新架構。
2. **簡單自建表單登錄**（NSYSU、NCNU）：更簡單，標準"POST 用戶名密碼拿 Cookie"模式，同樣兼容現有架構。
3. **聯邦登錄 / SAML / ADFS**（CUHK portal、YCCECE）與**瀏覽器 DOM 依賴**（HKU 擴展、CUHK CUSIS 方式 B）與**JS 渲染 SPA**（HKCT、EdUHK）：這三種都超出"純 HTTP 請求 + 服務端渲染 HTML"的假設。真正的技術阻塞點是——
   - SAML/ADFS 的認證票據交換通常涉及多次重定向和簽名斷言，雖然理論上可以用純 HTTP 客戶端完整實現（像很多企業 SSO SDK 做的那樣），但工作量和維護成本遠高於簡單表單登錄，且規則各校的 IdP 配置可能不同；
   - JS 渲染 SPA 意味著登錄表單本身是前端 JavaScript 動態生成的，純 HTTP GET 看不到真實的登錄請求目標，必須用瀏覽器自動化或者逆向其 API 調用（兩者工作量都明顯更高，且逆向私有 API 存在穩定性風險）；
   - 這些案例裡沒有一個是"學校沒有登錄入口"，而是"登錄入口的技術形態超出現有解析器抽象"——**是否要為這類學校新增一個 WebView 輔助或 OAuth/SAML 客戶端的新架構分支，是一個獨立於"調研"的架構決策，需要先討論，不應該在調研階段順手決定**（與第一階段報告的立場一致）。

## 6. 為什麼仍然是"已移植學校數 = 0"

和第一階段相同的准入邏輯：即使本階段找到了 5 所"技術棧兼容、無驗證碼"的高優先候選（NSYSU、NCNU、南亞技術學院、樹人醫專、臺中科大），**沒有一所完成了"用真實學生賬號登錄 → 確認登錄後課表頁面的真實 HTML 結構 → 寫出並跑通解析器 → 人工核實字段映射正確"這一串動作**。倉庫准入規則明確要求"解析器候選合理"且不接受"未進行賬戶登錄或真實課表導入"的條目被標為已支持。本階段的只讀探測只能把候選從"完全沒有任何已知入口"推進到"已知登錄表單字段、已知認證技術棧、已排除驗證碼阻塞"，離"可用"還差最後、也是最關鍵的一步:**真實賬號實測**。沒有這一步,寫出來的解析器只能是"猜測字段名稱"的空中樓閣,寫了也無法驗證對錯——這正是 `AGENTS.md`"嚴禁偽造驗證通過"的邊界,本階段選擇繼續停在"調研+技術預判",不寫無法自證的解析器代碼。

## 7. 優先學校建議（回應用户要求⑤）

按"技術可行性 × 風險 × 所需驗證"排序，建議的前 5 所高優先候選：

| 排序 | 學校 | 技術路徑 | 風險 | 需要的賬號驗證 |
|---|---|---|---|---|
| 1 | 國立中山大學 NSYSU | 簡單表單 POST → Cookie 會話，複用現有 HTTP+Jsoup 架構 | 低（無驗證碼，字段簡單） | 需 1 個真實學生賬號登錄後，找到"我的課表"頁面 URL 並截取其 HTML 結構 |
| 2 | 國立暨南國際大學 NCNU | Laravel 風格表單 POST（`_token` CSRF） | 低 | 同上 |
| 3 | 南亞科技學校財團法人南亞技術學院 | 經典 ASP.NET WebForms（VIEWSTATE 回傳），可能可以直接復用倉庫里已有的"強智/正方老版"VIEWSTATE 處理邏輯 | 低-中（需確認是否已有複用工具函數） | 同上 |
| 4 | 樹人醫護管理專科學校 | ASP.NET WebForms，但字段名含"uAuthorizationCodeInput"疑似授權碼選項 | 中（需先排除授權碼是否強制） | 同上 + 確認授權碼字段是否可留空 |
| 5 | 國立臺中科技大學 NUTC | ASP.NET WebForms（ePortal 品牌） | 低-中（未見驗證碼，但"ePortal"疑似商用套件，登錄後頁面結構未知） | 同上 |

**架構建議**：先做 1-2 所做技術驗證（建議 NSYSU + 南亞技術學院，分別代表"極簡表單"和"經典 ASP.NET WebForms"兩類架構），跑通"登錄 → 課表頁抓取 → 解析"全流程、補齊測試和脫敏 fixture 後，再視結果決定是否批量複製到同類架構的其他候選——**不建議現在就為 ADFS/SAML 聯邦登錄或 JS-SPA 新增架構分支**，優先級應該放在後面，且需要先有共識再動工。

## 8. 仍然沒做完的部分（誠實聲明邊界）

- 第 4 節的人工表單核實只做了 11 所，台灣 30 個主機名級命中里還有 ~19 所、香港的港專/教育大學兩所的真實登錄機制、澳門之外是否有遺漏，都還沒有人工確認。
- 所有"has_portal_signal"但本輪未放進第 4 節表格的學校，狀態是"自動關鍵詞命中，未人工核實",不能當結論用。
- 本輪沒有對"weak_text_signal_only"（台 38、港 5、澳 3）和"no_signal_on_homepage"（台 10、港 1、澳 1）這些學校做二次深挖（比如找二級學生入口頁面、或檢查是否需要 JS 渲染才能看到入口）——它們目前的"無信號"結論同樣只反映本輪方法的邊界，不是"確證不存在"。
- 14 所台灣學校主頁 404、9 所超時、若干證書錯誤,這些屬於"讀取失敗",不能歸入"沒有教務入口"。

## 9. 本輪實際產出

- 本文件（`docs/twhkmo-adapt-survey-part2.md`），本地 commit 到既有分支 `docs/twhkmo-adapt-survey`，**仍未 push,未開 PR**。
- 原始掃描/驗證數據保存在本機 scratch 工作區 `.research/`（`probe_homepages.py`、`verify_portal_hits.py`、`twhkmo_full_list.json`、`twhkmo_probe_results.json`、`twhkmo_verified_candidates.json`、`full_host_token_list.txt`），未提交進 git。
- 代碼/目錄數據（`schools.json`、`official_schools.json`、任何解析器）**依然沒有任何修改**，已移植學校數維持 **0**。
- 本輪產生的 PR：**仍然是 0 個**。
