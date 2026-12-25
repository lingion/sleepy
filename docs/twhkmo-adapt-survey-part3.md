# 台灣 / 香港 / 澳門高校教務適配調研 — 第三階段（2026-12-25 23:5x CST）

> 承接 [part1](twhkmo-adapt-survey.md)（旗艦校抽樣）與 [part2](twhkmo-adapt-survey-part2.md)（181 校主頁信號全量掃描）。本階段對第二階段篩出的台灣主機名級候選中**尚未逐一核實的全部 ~19 所**、以及香港剩餘候選（港專學院、香港教育大學）做了同等深度的只讀入口核驗——每所都記錄來源 URL、HTTP 狀態、頁面標題、登錄表單字段名、驗證碼/MFA/SSO 證據原文、分類理由，誤報與無法訪問明確區分。過程中發現並修正了 part2 的一處分類錯誤（見第 1 節）。**已移植學校數依然是 0**,原因不變（無任何一所完成真實賬號實測）。

## 1. 對 part2 的修正：NSYSU 實際上有驗證碼

part2 第 4 節把國立中山大學 NSYSU 列為"未見驗證碼字段"的高優先候選，**這是錯誤的,本階段重新抓取並核對了登錄頁完整 HTML 後予以修正**：

```
<div class="verify-code"> 驗證碼：<input type="text" id="anscheck" name="anscheck" size="6" maxlength="4" value="" autocomplete="off" >
<img src="/views/index/showpic.php" id="img" alt="看不清，請換一張" />
```

第一遍覆核時我只檢索了"password"關鍵詞附近的上下文，沒有看到這段獨立的驗證碼區塊，因而誤判。NSYSU **應從"高優先候選"移出,改列入"有入口但驗證碼阻塞"**,與弘光科大、勤益科大同組。按第 5 條鐵律(嚴禁繞過驗證碼),此校暫不可自動化導入。

## 2. 本階段核實的學校清單(逐校記錄)

方法與 part2 第 2 節相同(只讀 GET,不提交表單,不嘗試任何驗證碼/賬密組合)。原始結果見 `.research/deep_verify_results.json`(181 所主頁掃描 + 二次驗證的完整機器可讀記錄,未提交進 git)。下表按分類分組,每校附 HTTP 狀態、標題、證據摘要。

### 2.1 無開源實現、登錄入口乾淨、架構與現有 HTTP+Jsoup 解析兼容(無驗證碼/MFA 證據)

| 學校 | 最終可達 URL | HTTP | 頁面標題 | 登錄表單字段 | 驗證碼證據 |
|---|---|---|---|---|---|
| 國立暨南國際大學 NCNU | `sso.ncnu.edu.tw/login` | 200 | National Chi Nan University 國立暨南國際大學 | `_token`(CSRF)/`uid`/`password`/`remember` | 無 `<img>` 驗證碼,無相關關鍵詞 |
| 國立中興大學 NCHU | `ccidp.nchu.edu.tw/login?service=https://cportal.nchu.edu.tw/cas_login/` | 200 | **CAS - Central Authentication Service Login** | `username`/`password`/`execution`(隱藏票據)/`_eventId=submit`/`geolocation`(隱藏) | 無驗證碼/MFA 關鍵詞命中 |
| 台鋼科技大學 TSUST | `portal.tsust.edu.tw` | 200 | 台鋼科技大學 單一登入系統 | 有 `type="password"` 字段(詳細字段名見原始記錄) | 無驗證碼關鍵詞命中 |
| 明志科技大學 MCUT | `portal.mcut.edu.tw` → JS 跳轉 → `/index.do` | 200 | 明志校園入口網 | 有 `type="password"` 字段 | 二次請求後無驗證碼關鍵詞命中 |
| 真理大學 AU | `sso.au.edu.tw/` → meta-refresh → `/portal/` | 200 | 真理大學校務資訊系統 | 有 `type="password"` 字段(ASP.NET GridView 風格) | 本輪未在此頁面上找到驗證碼關鍵詞,但頁面較大(22KB),不排除驗證碼在登錄 POST 後才出現,**建議列為"初步乾淨",非終局結論** |
| 新生醫護管理專科學校 HSC | `portal.hsc.edu.tw/` → JS 跳轉 → `/index.do` | 200 | 新生e日遊 | 有 `type="password"` 字段 | 本輪頁面文本未見驗證碼關鍵詞,同上保留"初步乾淨"措辭 |
| 嶺東科技大學 LTU | `portal.ltu.edu.tw/` → JS 跳轉 → `/index.do` | 200 | 資訊入口網 | 有 `type="password"` 字段 | 同上,"初步乾淨" |

**重要架構發現**:明志科大、新生醫專、嶺東科大、以及下面被驗證碼擋住的國立臺東專科/國立臺灣體育大學/台南應用科大/中國醫藥大學,首頁返回的是**字節級完全相同的 684 字節模板**(帶 CSP nonce 的空殼頁,內嵌 `location.href="index.do?thetime="+thetime` 跳轉腳本),這強烈暗示這些學校使用的是**同一個商用 Java(`.do` 後綴符合 Struts/類似框架)校園入口網產品**。如果這個假設成立,**對這一個共享平台寫一套解析邏輯,理論上可以覆蓋好幾所學校**,類似大陸正方/強智覆蓋大量學校的模式——但這只是基於頁面模板相同的推測,沒有驗證這幾所學校登錄後的課表頁面結構是否也相同,不能現在就斷定"一套代碼通吃"。

### 2.2 有登錄入口,但確認驗證碼/MFA 阻塞(不得繞過)

| 學校 | URL | 驗證碼/MFA 證據原文 |
|---|---|---|
| 國立中山大學 NSYSU(**本輪修正**) | `sso.nsysu.edu.tw` | `驗證碼：<input name="anscheck" maxlength="4">` + `<img src="/views/index/showpic.php" alt="看不清，請換一張">` |
| 國立臺灣海洋大學 NTOU | `ais.ntou.edu.tw` | 標題"NTOU 國立臺灣海洋大學教學務系統",頁面命中關鍵詞 `驗證碼`/`captcha`/`2fa` |
| 國立勤益科技大學 NCUT | `sso.ncut.edu.tw` | 驗證碼圖片接口 `/login_page.php?action=getCode&from=login`,表單字段含 `verify_code` |
| 國立臺東專科學校 NTC | `portal.ntc.edu.tw` → `/index.do` | 二次請求頁面命中驗證碼關鍵詞(標題"國立臺東專科學校-National Taitung College Since 1928") |
| 國立臺灣體育運動大學 NTUS | `portal.ntus.edu.tw` → `/index.do` | 同上(標題"國立臺灣體育運動大學 校園資訊入口網") |
| 台南應用科技大學 TUT | `portal.tut.edu.tw` → `/index.do` | 同上(標題"南應大入口") |
| 中國醫藥大學 CMU | `portal.cmu.edu.tw` → `/index.do` | 同上(標題"中國醫藥大學校園入口網站") |
| 弘光科技大學(part2 已記錄) | `sso-portal.hk.edu.tw/Auth/Login` | 表單字段顯式含 `captcha` |

### 2.3 聯邦登錄(Microsoft 365/ADFS/SAML 或 Google Workspace)——需要新架構分支,非驗證碼問題

| 學校 | URL | 證據 |
|---|---|---|
| 龍華科技大學 LHU | `sso.gm.lhu.edu.tw` → 重定向到 `accounts.google.com` | 頁面標題"Sign in - Google Accounts",`service=mail` 參數——這是 **Google Workspace for Education(G Suite)登錄**,不是校內自建系統,也不是驗證碼問題,是完全不同的 OAuth/Google 身份體系 |
| 港專學院 HKCT(part2 誤判為"false positive",本輪修正) | `portal.hkct.edu.hk` → meta-refresh → `https://ctihe.sharepoint.com/sites/portal` | 明確重定向到 **Microsoft SharePoint**,認證走 Microsoft 365/Azure AD,和 CUHK portal、YCCECE 屬同一類(ADFS/聯邦登錄) |
| 香港中文大學 CUHK(part2 已記錄) | `portal.cuhk.edu.hk` | ADFS 證據 |
| 耀中幼教學院 YCCECE(part2 已記錄) | `portal.yccece.edu.hk/YCCECE-Portal/welcome-to-student` | 跳轉到 `sts.yccece.edu.hk/adfs/ls/?SAMLRequest=...` |

### 2.4 誤報:頁面存在但不是個人課表系統的入口(區分"假陽性"與"無法訪問")

| 學校 | URL | 誤報原因 |
|---|---|---|
| 元智大學 YZU | `portalfun.yzu.edu.tw/YZCare/login.htm` | 標題"元智大學**家長**關懷系統"——這是面向家長的學生在校狀況查詢系統,不是學生本人的課表系統,受眾不對 |
| 輔仁大學 FJU(`/staff/` 路徑) | `portal.fju.edu.tw/staff/` | 標題"輔仁大學 - **教職員工**資訊入口網"——是教職員入口,不是學生入口;`/student/` 路徑本輪請求返回無限重定向循環(`HTTP 302` 循環),技術上暫時打不開,**這是"無法訪問"而不是"沒有這個入口"** |
| 淡江大學 TKU | `www.sis.tku.edu.tw` | 點進"登入"按鈕實際指向 `account.sis.tku.edu.tw/Authorize/Sso/Login`,但整個 `sis.tku.edu.tw` 站點暴露的模塊是導師/請假/獎懲/操行/獎學金/助學金/學雜費減免/社團/諮商輔導/求職求才——是"學務系統"(學生事務行政),**沒有課表/選課模塊**,搜不到的不是登錄入口,是"找錯了子系統",淡江真正的課表系統域名本輪未定位到 |
| 嶺東科技大學 LTU 的 `aisweb.ltu.edu.tw/eis/` | 同上 URL | 標題"116 學年度入學意願登記"——是**招生階段的入學意願登記頁**,不是在校生課表系統;嶺東真正有效的候選是 2.1 節里的 `portal.ltu.edu.tw/index.do`,兩個域名不要混淆 |

### 2.5 無法訪問 / 本輪方法失效,需要更深入手段(不是"不存在",是"本輪夠不到")

| 學校 | URL | 狀況 |
|---|---|---|
| 國立陽明交通大學 NYCU | `portal.nycu.edu.tw` | 首頁 body 文本長度為 0,4 個外部腳本引用——是前端 JS 框架渲染的 SPA,純文本 HTTP GET 看不到真實登錄表單 |
| 香港教育大學 EdUHK | `myportal.eduhk.hk/index.html` → JS 跳轉 → `myportal.eduhk.hk/myEdUHK/` | 跟蹤了一層跳轉,但 `myEdUHK/` 頁面本身是否還要再跳轉、最終登錄機制是什麼,本輪未能在時間內繼續跟蹤到底,**懸而未決** |
| 國立臺南護理專科學校 NTIN | `sso.ntin.edu.tw` | 標題"國立臺南護理專科學校SSO單一入口網站",頁面有 4192 字文本但本輪用的簡單正則沒找到 `type="password"` 字段(可能是不同的屬性寫法或 JS 動態插入),**需要更仔細的人工頁面讀取** |
| 臺北市立大學 UTaipei | `portal.utaipei.edu.tw` | 標題"Portal",body 僅 8 字節可見文本——同樣疑似 JS SPA 殼子,本輪未跟進其 JS bundle 找真實登錄端點 |
| 黎明技術學院 LIT | `sso.lit.edu.tw` | 本輪請求仍然 SSL 握手失敗(`EOF occurred in violation of protocol`),連續兩輪都無法建立 TLS 連接——**這是"讀取失敗",不能歸為"沒有入口"**;`sso1.lit.edu.tw`(規章頁)和 `sso2.lit.edu.tw`(研究生頁)能訪問但不是登錄頁本身 |
| 嘉南藥理大學 CNU | `ais.cnu.edu.tw` | 頁面加載 `jquery-3.3.1.min.js`/`BLib.js`,疑似另一套 JS 渲染框架,本輪未繼續深挖其 API |

## 3. 關於"NSYSU 驗證碼是否真的阻塞"的重點評估(回應用戶要求)

結論:**是,NSYSU 的驗證碼是真實的、會阻塞自動化的技術障礙,不是誤報**。證據:`anscheck` 字段(`maxlength="4"`,典型驗證碼長度)搭配 `<img src="/views/index/showpic.php" alt="看不清，請換一張">`——`alt` 文字"看不清，請換一張"是中文網站驗證碼圖片的標準提示語,`showpic.php` 這個端點名稱本身就是"顯示圖片"的意思,前端 JS 里也有明確的錯誤提示文案 `"驗證碼有誤，請重新輸入 Verification code error,please re-enter"`。這三處證據互相印證,不是關鍵詞誤觸發。按任務第 5 條鐵律("嚴禁繞過認證、驗證碼"),**NSYSU 在沒有人工介入識別驗證碼的前提下,不能做成自動化定時抓取的學校適配**——除非 Sleepy 未來決定支持"每次導入都彈出驗證碼圖片讓用戶自己輸入"這種交互模式(這和現有"用戶輸入賬密→後台自動解析"的一次性配置流程不同,是否要支持這種模式本身是一個產品決策,不是本輪調研能替你定的)。

## 4. 關於"NCNU 等簡單表單能否接入現有 HTTP 架構"的重點評估

結論:**技術上可行,且 NCHU 的發現比 NCNU 更有利**。具體分兩類:

- **NCNU(Laravel 風格簡單表單)**:流程是 GET 登錄頁→解析隱藏的 `_token` CSRF 值→POST `uid`+`password`+`_token`→服務端返回帶會話 Cookie 的重定向。這和 Sleepy 現有 `JwParserRegistry` 的"HTTP 請求+Cookie 會話+Jsoup 解析"假設完全兼容,不需要新架構,唯一要補的是"登錄後的課表頁面在哪、怎麼解析"——這必須有真實賬號才能確認。
- **NCHU(標準 CAS 協議,比自建表單更規範)**:這是比"自建表單"更好的消息——CAS(Central Authentication Service)是一個**有公開規範的標準協議**(Jasig/Apereo CAS),流程固定:①GET 登錄頁拿到 `execution` 票據;②POST `username`+`password`+`execution`+`_eventId=submit`;③服務端驗證通過後重定向到 `service` 參數指定的地址並附帶 service ticket;④用 service ticket 換取應用內會話。這個協議本身就是為"客戶端程序化處理"設計的(不依賴瀏覽器 JS),比很多學校自己攢的 ASP.NET WebForms 登錄(需要處理 `__VIEWSTATE` 這類實現細節)更容易正確實現,也更不容易因為學校改版而失效。**如果 Sleepy 要為台灣學校建一個"通用"登錄層,優先實現標準 CAS 客戶端邏輯,比為每個自建表單寫一次性適配更有槓桿——因為 CAS 協議如果被證實是台灣多所大學共享的基礎設施(中興大學已確認,其他掛 `sso.` 子域名但域名風格相似的學校值得用這個協議去試)。**

## 5. 更新後的優先學校建議(替換 part2 第 7 節)

NSYSU 因確認驗證碼移出高優先名單;元智(家長系統)、輔仁 staff(員工系統)本就不是學生課表系統,原本也不該在候選里。更新後的前 5:

| 排序 | 學校 | 技術路徑 | 風險 | 需要的賬號驗證 |
|---|---|---|---|---|
| 1 | 國立中興大學 NCHU | 標準 CAS 協議(`execution` 票據+表單 POST) | 低(協議規範、無驗證碼證據) | 需要真實學生賬號登錄後,找到 `cportal.nchu.edu.tw/cas_login/` 之後課表頁面的真實 URL 與 HTML 結構 |
| 2 | 國立暨南國際大學 NCNU | Laravel CSRF 表單 POST | 低 | 同上 |
| 3 | 明志科技大學 MCUT | 經由 `/index.do` 的校園入口網(疑似共享 Java 平台),本輪未見驗證碼 | 低-中(登錄 POST 後是否出現驗證碼,本輪未驗證到底) | 同上 + 確認登錄提交後是否仍要求驗證碼 |
| 4 | 台鋼科技大學 TSUST | 自建"單一登入系統",本輪未見驗證碼 | 低-中(字段細節未逐一核對) | 同上 |
| 5 | 真理大學 AU / 新生醫護管理專科學校 HSC / 嶺東科技大學 LTU(三選一探路) | 疑似同一共享 Java 校園入口網平台,登錄頁本輪未見驗證碼 | 中(尚未確認是否真的是同一套代碼,也未確認登錄後頁面結構) | 需要賬號驗證,且建議先只選一所把"這個共享平台能不能走通"驗證清楚,再決定要不要批量複製到另外兩所 |

**驗證碼/聯邦登錄阻塞名單(不建議近期投入)**:NSYSU、NTOU、NCUT、NTC、NTUS、TUT、CMU、弘光科大(以上驗證碼阻塞)+ CUHK、YCCECE、HKCT、LHU(以上聯邦登錄,需要新架構分支,優先級應該在後面)。

## 6. 仍未解決、需要繼續深挖的部分(誠實聲明邊界)

- NYCU、EdUHK、UTaipei、CNU 的真實登錄機制本輪仍未確認(JS 渲染或多層跳轉,受限於"只讀 HTTP 文本請求"這個方法本身,需要帶 JS 執行的瀏覽器環境才能繼續,或者要花時間逆向其 API 調用)。
- 黎明技術學院的 TLS 握手持續失敗,兩輪都讀不到,需要換個網絡環境或工具重試。
- "共享 Java 校園入口網平台"的假設(明志/新生醫專/嶺東/真理,以及驗證碼組的臺東/體大/南應大/中國醫藥)只驗證到"首頁模板字節相同",沒有驗證"登錄後課表頁面結構是否也相同"——這一步沒有賬號無法確認,不能當結論用。
- 台灣 149 所里,本輪(part2+part3 合計)只對主機名級命中的約 30 所做了這個深度,對"weak_text_signal_only"(38 所)和"no_signal"(10 所)完全沒有二次深挖。

## 7. 本輪實際產出

- 本文件(`docs/twhkmo-adapt-survey-part3.md`),本地 commit 到既有分支 `docs/twhkmo-adapt-survey`,**仍未 push,未開 PR**。
- 原始核實數據追加到本機 scratch `.research/deep_verify.py`、`.research/deep_verify_targets.json`、`.research/deep_verify_results.json`、`.research/deep_verify_followups.json`,未提交進 git。
- 代碼/目錄數據依然沒有任何修改,已移植學校數維持 **0**,PR 數維持 **0**。
