# 白銀之城 抽卡紀錄匯出工具（改良版）
#
# 做法：
# 1. 在本機開一個迷你伺服器，提供「代理自動設定檔 (PAC)」，只讓抽卡網域連不上，其他網站照常連線。
# 2. 你在遊戲裡打開抽卡頁，會出現錯誤畫面，上面有完整連結。按 Ctrl+A、Ctrl+C 複製。
# 3. 腳本偵測到剪貼簿出現連結，立刻換取 token 並抓完全部分頁，存成 JSON。
# 4. 可以連續匯出多個破幕類型，按 Ctrl+C 結束時會自動還原所有網路設定。
#
# 輸出位置：桌面\sp_gacha\<UID>\pool_<編號>.json（非繁中介面存在 <UID>\<lang>\），累積保存、自動去重。
# 憑證（ticket、token）只留在記憶體，不會寫入任何檔案。
#
# 用法：powershell -ExecutionPolicy Bypass -File .\sp_gacha.ps1
# 若遊戲網頁沒有出現錯誤畫面而是正常載入，改用： ... -File .\sp_gacha.ps1 -Mode Block
param(
  [ValidateSet('Pac','Block')] [string]$Mode = 'Pac',
  [int]$PacPort = 18733,
  [int]$IdleMinutes = 15,
  [string]$OutDir = ''
)

$ErrorActionPreference = 'Stop'
$GachaHost = 'pd-release-asia-gacha.silverpalacegame.com'
$Base      = "https://$GachaHost"
$Reg       = 'HKCU:\Software\Microsoft\Windows\CurrentVersion\Internet Settings'
if (-not $OutDir) { $OutDir = Join-Path ([Environment]::GetFolderPath('Desktop')) 'sp_gacha' }
$UA        = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Safari/537.36'
$PacUrl    = "http://127.0.0.1:$PacPort/proxy.pac"

# 本程式自己的請求一律直連，不走系統代理
[System.Net.WebRequest]::DefaultWebProxy = $null
Add-Type -AssemblyName System.Web
New-Item -ItemType Directory -Force $OutDir | Out-Null

if (-not ('SP.Wi' -as [type])) {
  Add-Type -Namespace SP -Name Wi -MemberDefinition '[DllImport("wininet.dll")] public static extern bool InternetSetOption(IntPtr h, int o, IntPtr b, int l);'
}
function Update-SystemProxy {
  [void][SP.Wi]::InternetSetOption([IntPtr]::Zero, 39, [IntPtr]::Zero, 0)
  [void][SP.Wi]::InternetSetOption([IntPtr]::Zero, 37, [IntPtr]::Zero, 0)
}

# ---------- 記下原本的網路設定，結束時還原 ----------
$p = Get-ItemProperty $Reg
$old = @{
  Auto   = $p.AutoConfigURL
  Server = $p.ProxyServer
  Enable = [int]$p.ProxyEnable
}
# 若上次異常結束留下了本工具的設定，不要把它當成「原本的設定」
if ($old.Auto -eq $PacUrl) { $old.Auto = $null }
if ($old.Server -eq '127.0.0.1:9') { $old.Server = $null; $old.Enable = 0 }
function Restore-SystemProxy {
  try {
    if ($null -ne $old.Auto -and $old.Auto -ne '') { Set-ItemProperty $Reg AutoConfigURL $old.Auto -Type String }
    else { Remove-ItemProperty $Reg AutoConfigURL -ErrorAction SilentlyContinue }
    if ($null -ne $old.Server -and $old.Server -ne '') { Set-ItemProperty $Reg ProxyServer $old.Server -Type String }
    else { Remove-ItemProperty $Reg ProxyServer -ErrorAction SilentlyContinue }
    Set-ItemProperty $Reg ProxyEnable $old.Enable -Type DWord
    Update-SystemProxy
  } catch { Write-Warning "還原網路設定時發生錯誤：$($_.Exception.Message)" }
}

# ---------- 從剪貼簿找出抽卡連結 ----------
function Get-TicketUrl {
  $t = Get-Clipboard -Raw -ErrorAction SilentlyContinue
  if (-not $t) { return $null }
  # 錯誤畫面會把 &reg 與 &times 顯示成 ® 與 ×，這裡還原
  $t = $t.Replace([string][char]0xAE + 'ion=', '&region=').Replace([string][char]0xD7 + 'tamp=', '&timestamp=')
  $t = $t -replace '\s', ''
  $m = [regex]::Match($t, 'https://pd-release-asia-gacha\.silverpalacegame\.com/gacha/redirect\?\S*?sign=[0-9a-f]{32}')
  if ($m.Success) { return $m.Value }
  return $null
}

# ---------- 用連結換 token 並抓取全部分頁 ----------
function Get-GachaRows([string]$Url) {
  $pool = [regex]::Match($Url, 'pool_id=(\d+)').Groups[1].Value
  $uid  = [regex]::Match($Url, 'role_id=(\d+)').Groups[1].Value
  if (-not $uid) { $uid = 'unknown' }
  $ts   = [int64][regex]::Match($Url, 'timestamp=(\d+)').Groups[1].Value
  $age  = [DateTimeOffset]::UtcNow.ToUnixTimeSeconds() - $ts
  Write-Host "  卡池編號 $pool，ticket 已產生 $age 秒，立即驗證..."

  $s = New-Object Microsoft.PowerShell.Commands.WebRequestSession
  $s.UserAgent = $UA
  $r = Invoke-WebRequest $Url -WebSession $s -UseBasicParsing -MaximumRedirection 5
  $res = [Web.HttpUtility]::ParseQueryString($r.BaseResponse.ResponseUri.Query)['result']
  if ($res) { throw "驗證未通過 ($res)。可能是 ticket 已過期或已被使用；重新打開抽卡頁仍失敗時，請重開遊戲。" }
  $tok  = [regex]::Match($r.Content, 'GACHA_ACCESS_TOKEN\s*=\s*"([^"]*)"').Groups[1].Value
  $list = [regex]::Match($r.Content, 'GACHA_LIST_URL\s*=\s*"([^"]*)"').Groups[1].Value
  if (-not $list) { $list = '/server/index.php/gacha/get_list' }
  if (-not $tok)  { throw '沒有取得 token，ticket 可能已過期，請重新打開抽卡頁再試。' }

  $hdr = @{ Referer = "$Base/c_zhtw/gacha"; Authorization = "Bearer $tok" }
  $fetched = New-Object System.Collections.Generic.List[object]
  $cursor = ''; $total = 1; $page = 1
  while ($page -le $total) {
    $json = $null
    for ($try = 1; $try -le 3 -and -not $json; $try++) {
      try {
        $q = "page=$page&cursor=$([uri]::EscapeDataString($cursor))&t=$([DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds())"
        $resp = Invoke-WebRequest "$Base$($list)?$q" -WebSession $s -UseBasicParsing -Headers $hdr
        $json = [Text.Encoding]::UTF8.GetString($resp.RawContentStream.ToArray()) | ConvertFrom-Json
      } catch {
        if ($try -eq 3) { throw }
        Start-Sleep -Seconds 1
      }
    }
    if ($json.code -ne 0 -or -not $json.data) { throw "第 $page 頁失敗：code=$($json.code) desc=$($json.desc)" }
    if ($page -eq 1) { $total = [Math]::Max(1, [int]$json.data.total_page) }
    foreach ($i in $json.data.log_data) {
      $fetched.Add([pscustomobject]@{
        Uid = $uid; Pool = $pool; PoolType = $i.pool_type_name; Date = $i.date
        Type = $i.item_type_name; Name = $i.item_name; Level = [string]$i.level; Occ = 0
      })
    }
    $cursor = [string]$json.data.next_cursor
    Write-Host ("  第 {0} / {1} 頁" -f $page, $total)
    $page++
    Start-Sleep -Milliseconds 700
  }

  # 同一次十連的時間戳記相同，所以用「相同內容的第幾筆」(Occ) 當去重依據
  $count = @{}
  foreach ($x in $fetched) {
    $k = "$($x.Date)|$($x.Type)|$($x.Name)|$($x.Level)"
    if ($count.ContainsKey($k)) { $count[$k]++ } else { $count[$k] = 1 }
    $x.Occ = $count[$k]
  }
  return ,$fetched
}

# ---------- 寫入 JSON（UTF-8 無 BOM）；檔案被占用時改存備份檔 ----------
function Write-Json([string]$Text, [string]$File) {
  $enc = New-Object System.Text.UTF8Encoding($false)
  for ($try = 1; $try -le 3; $try++) {
    try { [System.IO.File]::WriteAllText($File, $Text, $enc); return $File }
    catch { Start-Sleep -Seconds 1 }
  }
  $name = 'backup_{0}_{1}' -f (Get-Date -Format 'yyyyMMdd_HHmmss'), (Split-Path $File -Leaf)
  $alt = Join-Path (Split-Path $File) $name
  [System.IO.File]::WriteAllText($alt, $Text, $enc)
  Write-Warning "無法寫入 $File（可能正被其他程式開啟），已改存到 $alt"
  return $alt
}

# ---------- 與歷史檔合併保存（JSON 格式與 Android 版相同） ----------
function Save-Pool([string]$Uid, [string]$Pool, $Rows, [string]$Lang) {
  if (-not $Lang) { $Lang = 'c_zhtw' }
  $dir = Join-Path $OutDir $Uid
  # 名稱會隨語言變動，其他語言分資料夾保存，避免同一筆紀錄被重複計算
  if ($Lang -ne 'c_zhtw') { $dir = Join-Path $dir $Lang }
  New-Item -ItemType Directory -Force $dir | Out-Null
  $file = Join-Path $dir "pool_$Pool.json"
  $inv = [System.Globalization.CultureInfo]::InvariantCulture
  $map = @{}
  if (Test-Path $file) {
    $old = [System.IO.File]::ReadAllText($file, [System.Text.Encoding]::UTF8) | ConvertFrom-Json
    foreach ($r in $old.records) {
      $d = $r.date
      # PowerShell 7 讀 JSON 時可能把日期字串轉成 DateTime，這裡還原成原格式
      if ($d -is [datetime]) { $d = $d.ToString('yyyy-MM-dd HH:mm:ss', $inv) }
      $x = [pscustomobject]@{
        Date = [string]$d; PoolType = $r.pool_type_name; Type = $r.item_type_name
        Name = $r.item_name; Level = [string]$r.level; Occ = [int]$r.occ
      }
      $map["$($x.Date)|$($x.Type)|$($x.Name)|$($x.Level)|$($x.Occ)"] = $x
    }
  }
  $new = 0
  foreach ($x in $Rows) {
    $k = "$($x.Date)|$($x.Type)|$($x.Name)|$($x.Level)|$($x.Occ)"
    if (-not $map.ContainsKey($k)) { $map[$k] = $x; $new++ }
  }
  $recs = @($map.Values | Sort-Object Date -Descending | ForEach-Object {
    [ordered]@{
      date = $_.Date; pool_type_name = $_.PoolType; item_type_name = $_.Type
      item_name = $_.Name; level = [int]$_.Level; occ = [int]$_.Occ
    }
  })
  $doc = [ordered]@{
    schema_version = '1.0'
    game           = 'silver-palace'
    source         = [ordered]@{ app = 'sp-gacha-export'; app_version = '0.1.0'; platform = 'windows' }
    exported_at    = (Get-Date).ToString('yyyy-MM-dd''T''HH:mm:sszzz', $inv)
    uid            = $Uid
    lang           = $Lang
    pool_id        = [int]$Pool
    date_timezone  = 'server'
    total          = $recs.Count
    records        = $recs
  }
  $file = Write-Json ($doc | ConvertTo-Json -Depth 5) $file
  return @{ New = $new; Total = $map.Count; File = $file }
}

# ---------- 啟動迷你 PAC 伺服器 ----------
$pac = @(
  'function FindProxyForURL(url, host) {',
  '  if (host == "pd-release-asia-gacha.silverpalacegame.com") return "PROXY 127.0.0.1:9";',
  '  return "DIRECT";',
  '}'
) -join "`n"
$state = [hashtable]::Synchronized(@{ Run = $true; Hits = 0 })
$ps = $null; $rs = $null

try {
  if ($Mode -eq 'Pac') {
    try {
      $probe = New-Object System.Net.Sockets.TcpListener([System.Net.IPAddress]::Loopback, $PacPort)
      $probe.Start(); $probe.Stop()
    } catch { throw "連接埠 $PacPort 已被佔用，請加上參數 -PacPort 18734（或其他數字）。" }

    $rs = [runspacefactory]::CreateRunspace(); $rs.Open()
    $rs.SessionStateProxy.SetVariable('state', $state)
    $rs.SessionStateProxy.SetVariable('pac', $pac)
    $rs.SessionStateProxy.SetVariable('port', $PacPort)
    $ps = [powershell]::Create(); $ps.Runspace = $rs
    [void]$ps.AddScript({
      $l = New-Object System.Net.Sockets.TcpListener([System.Net.IPAddress]::Loopback, $port)
      $l.Start()
      try {
        while ($state.Run) {
          if (-not $l.Pending()) { Start-Sleep -Milliseconds 50; continue }
          $c = $l.AcceptTcpClient()
          try {
            $st = $c.GetStream(); $st.ReadTimeout = 2000
            $buf = New-Object byte[] 4096; [void]$st.Read($buf, 0, $buf.Length)
            $body = [Text.Encoding]::ASCII.GetBytes($pac)
            $head = [Text.Encoding]::ASCII.GetBytes("HTTP/1.1 200 OK`r`nContent-Type: application/x-ns-proxy-autoconfig`r`nContent-Length: $($body.Length)`r`nCache-Control: no-store`r`nConnection: close`r`n`r`n")
            $st.Write($head, 0, $head.Length); $st.Write($body, 0, $body.Length); $st.Flush()
            $state.Hits++
          } catch {} finally { $c.Close() }
        }
      } finally { $l.Stop() }
    })
    [void]$ps.BeginInvoke()
    Set-ItemProperty $Reg AutoConfigURL $PacUrl -Type String
  } else {
    # Block 模式：所有網站都暫時連不上（舊做法），只在 Pac 模式無效時使用
    Set-ItemProperty $Reg ProxyServer '127.0.0.1:9' -Type String
    Set-ItemProperty $Reg ProxyEnable 1 -Type DWord
  }
  Update-SystemProxy

  Write-Host ''
  Write-Host '=== 白銀之城 抽卡紀錄匯出 ===' -ForegroundColor Cyan
  if ($Mode -eq 'Pac') { Write-Host '目前只有抽卡網域會連不上，其他網站正常。' }
  else { Write-Host '【Block 模式】目前整台電腦暫時斷網，結束後會自動還原。' -ForegroundColor Yellow }
  Write-Host '1. 到遊戲裡打開要匯出的「破幕紀錄」，頁面會顯示 Failed to load URL 的錯誤。'
  Write-Host '2. 在錯誤畫面按 Ctrl+A、Ctrl+C。腳本會立刻處理。'
  Write-Host '3. 想匯出其他類型，就切換類型後重複步驟 1、2。結束請按 Ctrl+C。'
  Write-Host '（這段期間遊戲內的抽卡頁會一直顯示錯誤，這是正常的。）'
  Write-Host ''

  Set-Clipboard ' '
  $used = @{}
  $idle = (Get-Date).AddMinutes($IdleMinutes)
  $lastHits = 0
  while ((Get-Date) -lt $idle) {
    if ($Mode -eq 'Pac' -and $state.Hits -ne $lastHits) {
      $lastHits = $state.Hits
      Write-Host "[系統已載入代理設定 (第 $lastHits 次)]" -ForegroundColor DarkGray
    }
    $url = Get-TicketUrl
    if ($url) {
      Set-Clipboard ' '
      $ticket = [regex]::Match($url, 'ticket=([0-9a-f]+)').Groups[1].Value
      if ($used.ContainsKey($ticket)) {
        Write-Host '  這個連結已經送出過，請重新打開抽卡頁取得新連結。' -ForegroundColor Yellow
        continue
      }
      $used[$ticket] = $true
      try {
        $rows = Get-GachaRows $url
        $lang = [regex]::Match($url, 'lang=([a-z_]+)').Groups[1].Value
        $info = Save-Pool $rows[0].Uid $rows[0].Pool $rows $lang
        Write-Host ("  完成：{0}（{1} 筆），新增 {2} 筆，累積 {3} 筆" -f $rows[0].PoolType, $rows.Count, $info.New, $info.Total) -ForegroundColor Green
        Write-Host "  檔案：$($info.File)"
        Write-Host '  可以切換到下一個類型，或按 Ctrl+C 結束。'
        Write-Host ''
      } catch {
        Write-Host "  失敗：$($_.Exception.Message)" -ForegroundColor Red
        Write-Host '  請重新打開抽卡頁，再複製一次。'
        Write-Host ''
      }
      $idle = (Get-Date).AddMinutes($IdleMinutes)
    }
    Start-Sleep -Milliseconds 150
  }
  Write-Host "已閒置 $IdleMinutes 分鐘，自動結束。"
}
finally {
  $state.Run = $false
  if ($ps) { try { Start-Sleep -Milliseconds 200; $ps.Stop(); $ps.Dispose(); $rs.Close() } catch {} }
  Restore-SystemProxy
  Write-Host '網路設定已還原。' -ForegroundColor Cyan
}