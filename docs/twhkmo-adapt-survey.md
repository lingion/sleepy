# 臺灣、香港與澳門高校個人課表調研

截至 2026 年 12 月 26 日，香港大學和香港中文大學各有一個採用 MIT 授權的開源專案，能處理登入後的個人課表。兩者都可供研究。Sleepy 尚未用這兩校的學生帳號驗證匯入流程。

## 名錄覆蓋

按 [官方學校名錄](../scripts/data/official_schools.json) 的 `region` 統計，181 筆資料中有 180 筆填寫 `homepage_url`。香港的明德學院缺少此欄位。首頁數量只反映名錄完整度，無法推算可匯入課表的學校數量。

| 地區 | 名錄筆數 | 填有首頁 |
| --- | ---: | ---: |
| 臺灣 | 149 | 149 |
| 香港 | 22 | 21 |
| 澳門 | 10 | 10 |

## 個人課表來源

| 學校 | 開源實作與輸入 | 移植前要核對的資料 |
| --- | --- | --- |
| 香港大學 | [GarytheNoob/hku-timetable-exporter](https://github.com/GarytheNoob/hku-timetable-exporter) 的 `services/parserService.ts` 提供 `parseSisHtml()`，可從 SIS 的個人課表 HTML 提取課程。 | 用脫敏樣本核對當前頁面欄位、日期範圍及同一科目的多個上課時段。 |
| 香港中文大學 | [TOHgoto/cuhk-timetable-exporter](https://github.com/TOHgoto/cuhk-timetable-exporter) 透過 Selenium 讀取 CUSIS 的 My Weekly Schedule，逐週處理課表。 | 確認 WebView 能取得每週的內容及日期，保留停課、補課和不同週次的地點變化。 |

公開課程目錄和排課規劃器只能說明可選課程。確認學生已選課程需要個人課表資料。香港科技大學的 `admlu65.ust.hk` 會轉往 CAS 和 Shibboleth 登入頁，這條路徑仍缺少已選課程的頁面樣本。澳門的十筆學校資料也尚未取得可驗證的個人課表樣本。

## 臺灣部分學校的公開入口

下表記錄公開頁面可見的入口。國立中山大學的表單含 `anscheck` 和驗證碼圖片，國立勤益科技大學使用 `verify_code`。使用者可在 WebView 中操作登入表單，仍須逐校確認身分提供者是否允許內嵌瀏覽器，以及登入後能否讀取課表。多校共用 `/index.do` 路徑不足以判定課表格式相同。

| 學校 | 公開入口與跳轉 |
| --- | --- |
| 國立暨南國際大學 NCNU | `sso.ncnu.edu.tw/login` |
| 國立中興大學 NCHU | `ccidp.nchu.edu.tw/login?service=https://cportal.nchu.edu.tw/cas_login/` |
| 台鋼科技大學 TSUST | `portal.tsust.edu.tw` |
| 明志科技大學 MCUT | `portal.mcut.edu.tw` 透過 JavaScript 轉至 `/index.do` |
| 真理大學 AU | `sso.au.edu.tw/` 透過 meta refresh 轉至 `/portal/` |
| 新生醫護管理專科學校 HSC | `portal.hsc.edu.tw/` 透過 JavaScript 轉至 `/index.do` |
| 嶺東科技大學 LTU | `portal.ltu.edu.tw/` 透過 JavaScript 轉至 `/index.do` |
| 國立中山大學 NSYSU | `sso.nsysu.edu.tw` |
| 國立臺灣海洋大學 NTOU | `ais.ntou.edu.tw` |
| 國立勤益科技大學 NCUT | `sso.ncut.edu.tw` |
| 國立臺東專科學校 NTC | `portal.ntc.edu.tw` 轉至 `/index.do` |
| 國立臺灣體育運動大學 NTUS | `portal.ntus.edu.tw` 轉至 `/index.do` |
| 台南應用科技大學 TUT | `portal.tut.edu.tw` 轉至 `/index.do` |
| 中國醫藥大學 CMU | `portal.cmu.edu.tw` 轉至 `/index.do` |
| 弘光科技大學 | `sso-portal.hk.edu.tw/Auth/Login` |
