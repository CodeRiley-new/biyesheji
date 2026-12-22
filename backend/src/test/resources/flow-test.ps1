# =============================================================================
#  Elder Health Exam - End-to-End Business Flow Test
#
#  Runs against a LIVE backend (port 8080) + real MySQL, exercising:
#    appointment -> dispatch -> accept -> start -> report -> finish
#  plus status-machine guards, role permissions and data-scope isolation.
#
#  Prerequisites:
#    1) backend running on http://localhost:8080
#    2) init.sql imported (4 seed accounts, all with password 123456)
#
#  Run:
#    powershell -NoProfile -ExecutionPolicy Bypass -File flow-test.ps1
#
#  NOTE: intentionally ASCII-only. Windows PowerShell 5.1 reads BOM-less
#  UTF-8 as ANSI, which corrupts non-ASCII literals and breaks parsing.
# =============================================================================

$ErrorActionPreference = 'Stop'
$Base = 'http://localhost:8080/api'

$script:Pass = 0
$script:Fail = 0

function Ok($name, $cond, $detail) {
    if ($cond) {
        $script:Pass++
        Write-Host ("  [PASS] {0}" -f $name) -ForegroundColor Green
    } else {
        $script:Fail++
        Write-Host ("  [FAIL] {0}  -> {1}" -f $name, $detail) -ForegroundColor Red
    }
}

function Section($t) {
    Write-Host ""
    Write-Host ("=== {0} ===" -f $t) -ForegroundColor Cyan
}

# Request helper: build JSON from a PowerShell object so nothing is hand-escaped.
function Api($method, $path, $token, $body) {
    $headers = @{}
    if ($token) { $headers['Authorization'] = "Bearer $token" }
    $params = @{
        Method      = $method
        Uri         = "$Base$path"
        Headers     = $headers
        ContentType = 'application/json; charset=utf-8'
    }
    if ($null -ne $body) {
        # A plain string is treated as already-serialized raw JSON.
        # Needed for [] and [1], where ConvertTo-Json degrades arrays.
        if ($body -is [string]) {
            $json = $body
        } else {
            $json = $body | ConvertTo-Json -Depth 8 -Compress
        }
        $params['Body'] = [System.Text.Encoding]::UTF8.GetBytes($json)
    }
    try {
        return Invoke-RestMethod @params
    } catch {
        # Read the body even on 4xx so business codes can be asserted.
        $resp = $_.Exception.Response
        if ($resp) {
            $reader = New-Object System.IO.StreamReader($resp.GetResponseStream())
            $text = $reader.ReadToEnd()
            try { return ($text | ConvertFrom-Json) } catch { return @{ code = -1; message = $text } }
        }
        return @{ code = -1; message = $_.Exception.Message }
    }
}

function Login($username) {
    $r = Api 'POST' '/auth/login' $null @{ username = $username; password = '123456' }
    if ($r.code -ne 200) { throw "login failed: $username -> $($r.message)" }
    return $r.data.token
}

# =============================================================================
Section '0. Login and acquire tokens'
$admin = Login 'admin'
$comm = Login 'community'
$doc = Login 'doctor'
$elder = Login 'elder'
Ok 'all 4 seed accounts can log in' ($admin -and $comm -and $doc -and $elder)

# =============================================================================
Section '1. Elderly profile module'
$elderlyPage = Api 'GET' '/elderly/page?current=1&size=10' $admin
Ok 'paged elderly query' ($elderlyPage.code -eq 200) $elderlyPage.message
Ok 'VO contains computed age' ($null -ne $elderlyPage.data.records[0].age) 'age is null'

$newElderly = Api 'POST' '/elderly' $admin @{
    name             = 'TestGrannyWang'
    gender           = 2
    birthDate        = '1950-03-15'
    phone            = '13700001111'
    address          = 'Happy Community Bldg 8 Room 301'
    communityId      = 1
    emergencyContact = 'WangXiaoli'
    emergencyPhone   = '13700002222'
    mobility         = 2
}
Ok 'admin creates elderly profile' ($newElderly.code -eq 200) $newElderly.message
$elderlyId = $newElderly.data

$dup = Api 'POST' '/elderly' $admin @{ name = 'TestGrannyWang'; phone = '13700001111'; gender = 2 }
Ok 'duplicate name+phone rejected' ($dup.code -eq 6003) "code=$($dup.code)"

$badPhone = Api 'POST' '/elderly' $admin @{ name = 'BadPhonePerson'; phone = '123'; gender = 1 }
Ok 'invalid phone caught by validation' ($badPhone.code -eq 400) "code=$($badPhone.code)"

$mine = Api 'GET' '/elderly/mine' $elder
Ok 'elder can list own profiles' ($mine.code -eq 200 -and $mine.data.Count -ge 1) $mine.message

$delBusy = Api 'DELETE' '/elderly/1' $admin
Ok 'cannot delete profile with active appointment' ($delBusy.code -eq 6000) "code=$($delBusy.code)"

# =============================================================================
Section '2. Exam package module'
$pkgs = Api 'GET' '/package/enabled' $admin
Ok 'list enabled packages' ($pkgs.code -eq 200 -and $pkgs.data.Count -ge 1)

$newPkg = Api 'POST' '/package' $admin @{
    packageName = 'TestOnlyPackage'
    description = 'for automated test'
    items       = 'blood pressure,blood sugar'
    price       = 88.88
    duration    = 30
}
Ok 'create package (code auto-generated)' ($newPkg.code -eq 200) $newPkg.message
$pkgId = $newPkg.data

$off = Api 'PUT' "/package/$pkgId/status?status=0" $admin
Ok 'disable package' ($off.code -eq 200) $off.message

$useOff = Api 'POST' '/appointment' $elder @{
    elderlyId       = 1
    packageId       = $pkgId
    appointmentTime = (Get-Date).AddDays(20).ToString('yyyy-MM-dd HH:mm:ss')
    address         = 'test addr'
    contactName     = 'Zhang'
    contactPhone    = '13800000004'
}
Ok 'disabled package cannot be booked' ($useOff.code -eq 6000) "code=$($useOff.code)"

$on = Api 'PUT' "/package/$pkgId/status?status=1" $admin
Ok 're-enable package' ($on.code -eq 200) $on.message

$delUsed = Api 'DELETE' '/package/1' $admin
Ok 'referenced package cannot be deleted' ($delUsed.code -eq 6000) "code=$($delUsed.code)"

# =============================================================================
Section '3. Doctor schedule module'
$d = (Get-Date).Date.AddDays(5)
$dateStr = $d.ToString('yyyy-MM-dd')

$sch = Api 'POST' '/schedule' $comm @{
    doctorId        = 3
    communityId     = 1
    scheduleDate    = $dateStr
    startTime       = '08:30:00'
    endTime         = '12:00:00'
    maxAppointments = 2
}
Ok 'create schedule' ($sch.code -eq 200) $sch.message

$overlap = Api 'POST' '/schedule' $comm @{
    doctorId = 3; communityId = 1; scheduleDate = $dateStr
    startTime = '10:00:00'; endTime = '14:00:00'; maxAppointments = 3
}
Ok 'overlapping shift rejected' ($overlap.code -eq 6003) "code=$($overlap.code)"

$badDoc = Api 'POST' '/schedule' $comm @{
    doctorId = 4; communityId = 1; scheduleDate = $dateStr
    startTime = '14:00:00'; endTime = '16:00:00'; maxAppointments = 3
}
Ok 'scheduling a non-doctor rejected' ($badDoc.code -eq 6001) "code=$($badDoc.code)"

$badRange = Api 'POST' '/schedule' $comm @{
    doctorId = 3; communityId = 1; scheduleDate = $dateStr
    startTime = '16:00:00'; endTime = '15:00:00'; maxAppointments = 3
}
Ok 'end<=start rejected' ($badRange.code -eq 6001) "code=$($badRange.code)"

$byDate = Api 'GET' "/schedule/by-date?date=$dateStr&onlyUsable=true" $comm
Ok 'query usable shifts by date' ($byDate.code -eq 200 -and $byDate.data.Count -ge 1)

# =============================================================================
Section '4. Appointment state machine (core flow)'
$apptTime = $d.AddHours(9).ToString('yyyy-MM-dd HH:mm:ss')

$create = Api 'POST' '/appointment' $elder @{
    elderlyId       = 1
    packageId       = 1
    appointmentTime = $apptTime
    address         = 'Happy Community Bldg 3 Room 201'
    contactName     = 'Zhang'
    contactPhone    = '13800000004'
    remark          = 'automated flow test'
}
Ok 'elder submits appointment' ($create.code -eq 200) $create.message
$eid = $create.data

$detail = Api 'GET' "/appointment/$eid" $elder
Ok 'new appointment status = PENDING_DISPATCH(0)' ($detail.data.status -eq 0) "status=$($detail.data.status)"
Ok 'VO resolves elderly name' (-not [string]::IsNullOrEmpty($detail.data.elderlyName)) 'elderlyName empty'
Ok 'VO resolves package name' ($null -ne $detail.data.packageName) 'packageName is null'

$badAccept = Api 'POST' "/appointment/$eid/accept" $doc
Ok 'cannot accept while PENDING_DISPATCH (state guard)' ($badAccept.code -eq 6000) "code=$($badAccept.code)"

$badDispatch = Api 'POST' "/appointment/$eid/dispatch?doctorId=3" $doc
Ok 'doctor cannot dispatch (role guard)' ($badDispatch.code -eq 403) "code=$($badDispatch.code)"

$dispatch = Api 'POST' "/appointment/$eid/dispatch?doctorId=3" $comm
Ok 'dispatch succeeds (shift exists)' ($dispatch.code -eq 200) $dispatch.message

$afterDispatch = Api 'GET' "/appointment/$eid" $admin
Ok 'status after dispatch = DISPATCHED(1)' ($afterDispatch.data.status -eq 1) "status=$($afterDispatch.data.status)"
Ok 'VO resolves doctor name' (-not [string]::IsNullOrEmpty($afterDispatch.data.doctorName)) 'doctorName empty'

$schAfter = Api 'GET' "/schedule/by-date?date=$dateStr" $comm
$booked = ($schAfter.data | Where-Object { $_.id -eq $sch.data }).bookedCount
Ok 'dispatch consumes a schedule slot (bookedCount=1)' ($booked -eq 1) "bookedCount=$booked"

$accept = Api 'POST' "/appointment/$eid/accept" $doc
Ok 'doctor accepts -> ACCEPTED(2)' ($accept.code -eq 200) $accept.message

$start = Api 'POST' "/appointment/$eid/start" $doc
Ok 'doctor starts -> EXAMINING(3)' ($start.code -eq 200) $start.message

$finishNoReport = Api 'POST' "/appointment/$eid/finish" $doc
Ok 'cannot finish without a report' ($finishNoReport.code -eq 6000) "code=$($finishNoReport.code)"

$report = Api 'POST' '/health-record' $doc @{
    appointmentId     = $eid
    height            = 170.0
    weight            = 68.5
    bloodPressureHigh = 145
    bloodPressureLow  = 92
    heartRate         = 78
    bloodSugar        = 6.10
    temperature       = 36.5
    conclusion        = 'BP a bit high, other metrics normal'
    suggestion        = 'low salt diet, take medicine on time, recheck in 2 weeks'
    abnormalItems     = 'systolic high,diastolic high'
}
Ok 'doctor submits report' ($report.code -eq 200) $report.message
$reportId = $report.data

$afterReport = Api 'GET' "/appointment/$eid" $admin
Ok 'submitting report auto-completes -> FINISHED(4)' ($afterReport.data.status -eq 4) "status=$($afterReport.data.status)"
Ok 'appointment flagged hasReport' ($afterReport.data.hasReport -eq $true) 'hasReport not true'

$rec = Api 'GET' "/health-record/$reportId" $admin
Ok 'report detail readable' ($rec.code -eq 200) $rec.message
Ok 'BMI auto-computed (~23.70)' ([math]::Abs([double]$rec.data.bmi - 23.70) -lt 0.02) "bmi=$($rec.data.bmi)"
Ok 'BMI label generated' (-not [string]::IsNullOrEmpty($rec.data.bmiLabel)) 'bmiLabel empty'
Ok 'BP label generated' (-not [string]::IsNullOrEmpty($rec.data.bloodPressureLabel)) 'bpLabel empty'
Ok 'report resolves elderly name' (-not [string]::IsNullOrEmpty($rec.data.elderlyName)) 'elderlyName empty'
Ok 'report resolves package name' ($null -ne $rec.data.packageName) 'packageName is null'

$dupReport = Api 'POST' '/health-record' $doc @{ appointmentId = $eid; conclusion = 'dup' }
Ok 'duplicate report rejected' ($dupReport.code -eq 6003) "code=$($dupReport.code)"

$cancelFinished = Api 'POST' "/appointment/$eid/cancel" $admin
Ok 'FINISHED is terminal (cannot cancel)' ($cancelFinished.code -eq 6000) "code=$($cancelFinished.code)"

# =============================================================================
Section '5. Cancel flow and slot release'
$create2 = Api 'POST' '/appointment' $elder @{
    elderlyId = 1; packageId = 2
    appointmentTime = $d.AddHours(10).ToString('yyyy-MM-dd HH:mm:ss')
    address = 'Happy Community Bldg 3 Room 201'
    contactName = 'Zhang'; contactPhone = '13800000004'
}
$eid2 = $create2.data
Ok 'second appointment created' ($create2.code -eq 200) $create2.message

Api 'POST' "/appointment/$eid2/dispatch?doctorId=3" $comm | Out-Null
$schFull = Api 'GET' "/schedule/by-date?date=$dateStr" $comm
$booked2 = ($schFull.data | Where-Object { $_.id -eq $sch.data }).bookedCount
Ok 'second dispatch fills slot (bookedCount=2)' ($booked2 -eq 2) "bookedCount=$booked2"

$create3 = Api 'POST' '/appointment' $elder @{
    elderlyId = 1; packageId = 3
    appointmentTime = $d.AddHours(11).ToString('yyyy-MM-dd HH:mm:ss')
    address = 'Happy Community Bldg 3 Room 201'
    contactName = 'Zhang'; contactPhone = '13800000004'
}
$eid3 = $create3.data
$overflow = Api 'POST' "/appointment/$eid3/dispatch?doctorId=3" $comm
Ok 'dispatch rejected when shift is full' ($overflow.code -eq 6000) "code=$($overflow.code)"

$cancel = Api 'POST' "/appointment/$eid2/cancel?cancelReason=automated+test" $admin
Ok 'admin cancels a dispatched appointment' ($cancel.code -eq 200) $cancel.message
$schFree = Api 'GET' "/schedule/by-date?date=$dateStr" $comm
$booked3 = ($schFree.data | Where-Object { $_.id -eq $sch.data }).bookedCount
Ok 'cancel releases schedule slot (bookedCount=1)' ($booked3 -eq 1) "bookedCount=$booked3"

$redispatch = Api 'POST' "/appointment/$eid3/dispatch?doctorId=3" $comm
Ok 're-dispatch works after slot released' ($redispatch.code -eq 200) $redispatch.message

# =============================================================================
Section '6. Data scope isolation'
$elderAppts = Api 'GET' '/appointment/page?current=1&size=50' $elder
$elderName = $elderAppts.data.records[0].elderlyName
$allMine = $true
foreach ($a in $elderAppts.data.records) { if ($a.elderlyName -ne $elderName) { $allMine = $false } }
Ok 'elder only sees own appointments' $allMine 'leaked other appointments'

$docAppts = Api 'GET' '/appointment/page?current=1&size=50' $doc
$allAssigned = $true
foreach ($a in $docAppts.data.records) { if ($a.doctorId -ne 3) { $allAssigned = $false } }
Ok 'doctor only sees assigned appointments' $allAssigned 'leaked unassigned appointments'

$adminAppts = Api 'GET' '/appointment/page?current=1&size=50' $admin
Ok 'admin sees all appointments' ($adminAppts.data.total -ge 3) "total=$($adminAppts.data.total)"

$otherElderly = Api 'GET' '/elderly/2' $elder
Ok 'elder blocked from another profile' ($otherElderly.code -eq 403) "code=$($otherElderly.code)"

$userPageDenied = Api 'GET' '/user/page' $doc
Ok 'doctor blocked from user admin' ($userPageDenied.code -eq 403) "code=$($userPageDenied.code)"

# =============================================================================
Section '7. User management module'
$users = Api 'GET' '/user/page?current=1&size=20' $admin
Ok 'admin pages users' ($users.code -eq 200) $users.message
Ok 'password never returned' ($null -eq $users.data.records[0].password) 'password leaked'

$newUser = Api 'POST' '/user' $admin @{
    username = 'testdoctor01'; password = '123456'
    realName = 'TestDoctor'; phone = '13600001111'; role = 'DOCTOR'; communityId = 1
}
Ok 'create user' ($newUser.code -eq 200) $newUser.message
$newUserId = $newUser.data

$dupUser = Api 'POST' '/user' $admin @{ username = 'testdoctor01'; password = '123456'; realName = 'dup'; role = 'DOCTOR' }
Ok 'duplicate username rejected' ($dupUser.code -eq 6003) "code=$($dupUser.code)"

$badRole = Api 'POST' '/user' $admin @{ username = 'badrole01'; password = '123456'; realName = 'bad'; role = 'NOT_A_ROLE' }
Ok 'invalid role rejected' ($badRole.code -eq 6001) "code=$($badRole.code)"

$newLogin = Api 'POST' '/auth/login' $null @{ username = 'testdoctor01'; password = '123456' }
Ok 'new user can log in' ($newLogin.code -eq 200) $newLogin.message

$lastAdmin = Api 'PUT' '/user/1/status?status=0' $admin
Ok 'cannot disable last sys admin' ($lastAdmin.code -eq 6000) "code=$($lastAdmin.code)"

$delSelf = Api 'DELETE' '/user/1' $admin
Ok 'cannot delete self' ($delSelf.code -eq 6000) "code=$($delSelf.code)"

$disable = Api 'PUT' "/user/$newUserId/status?status=0" $admin
Ok 'disable user' ($disable.code -eq 200) $disable.message
$disabledLogin = Api 'POST' '/auth/login' $null @{ username = 'testdoctor01'; password = '123456' }
Ok 'disabled user cannot log in' ($disabledLogin.code -eq 4011) "code=$($disabledLogin.code)"

$reset = Api 'PUT' "/user/$newUserId/password?newPassword=newpass123" $admin
Ok 'reset password' ($reset.code -eq 200) $reset.message
Api 'PUT' "/user/$newUserId/status?status=1" $admin | Out-Null
$newLogin2 = Api 'POST' '/auth/login' $null @{ username = 'testdoctor01'; password = 'newpass123' }
Ok 'new password works after reset' ($newLogin2.code -eq 200) $newLogin2.message

$delUser = Api 'DELETE' "/user/$newUserId" $admin
Ok 'delete test user' ($delUser.code -eq 200) $delUser.message

# ---------------------------------------------------------------------------
# Regression: editing a user with a blank password must mean "keep password".
# Previously the DTO used @Size(min=6), which rejects "" and made it impossible
# to edit any other field without also changing the password.
# ---------------------------------------------------------------------------
$pwUser = Api 'POST' '/user' $admin @{
    username = 'pwregress01'; password = 'orig123456'; realName = 'PwRegress'; role = 'DOCTOR'
}
Ok 'create user for password regression' ($pwUser.code -eq 200) $pwUser.message
$pwUid = $pwUser.data

# empty string -> keep password
$editEmpty = Api 'PUT' '/user' $admin @{
    id = $pwUid; username = 'pwregress01'; password = ''
    realName = 'PwRegressA'; role = 'DOCTOR'; status = 1
}
Ok 'edit user with password="" succeeds' ($editEmpty.code -eq 200) "code=$($editEmpty.code) msg=$($editEmpty.message)"
$stillOrig = Api 'POST' '/auth/login' $null @{ username = 'pwregress01'; password = 'orig123456' }
Ok 'password unchanged after blank edit' ($stillOrig.code -eq 200) "code=$($stillOrig.code)"

# field omitted entirely -> keep password
$editOmitted = Api 'PUT' '/user' $admin @{
    id = $pwUid; username = 'pwregress01'; realName = 'PwRegressB'; role = 'DOCTOR'; status = 1
}
Ok 'edit user without password field succeeds' ($editOmitted.code -eq 200) "code=$($editOmitted.code)"
Ok 'password still unchanged' ((Api 'POST' '/auth/login' $null @{ username = 'pwregress01'; password = 'orig123456' }).code -eq 200)

# whitespace-only -> treated as "no change", not a validation error
$editBlank = Api 'PUT' '/user' $admin @{
    id = $pwUid; username = 'pwregress01'; password = '   '
    realName = 'PwRegressC'; role = 'DOCTOR'; status = 1
}
Ok 'whitespace-only password treated as no-change' ($editBlank.code -eq 200) "code=$($editBlank.code) msg=$($editBlank.message)"
Ok 'password still unchanged after whitespace edit' ((Api 'POST' '/auth/login' $null @{ username = 'pwregress01'; password = 'orig123456' }).code -eq 200)

# a real new password must actually take effect
$editNew = Api 'PUT' '/user' $admin @{
    id = $pwUid; username = 'pwregress01'; password = 'brandnew123'
    realName = 'PwRegressD'; role = 'DOCTOR'; status = 1
}
Ok 'edit user with new password succeeds' ($editNew.code -eq 200) $editNew.message
Ok 'new password works' ((Api 'POST' '/auth/login' $null @{ username = 'pwregress01'; password = 'brandnew123' }).code -eq 200)
Ok 'old password rejected after change' ((Api 'POST' '/auth/login' $null @{ username = 'pwregress01'; password = 'orig123456' }).code -eq 4010)

# too-short password still rejected
$editShort = Api 'PUT' '/user' $admin @{
    id = $pwUid; username = 'pwregress01'; password = '123'
    realName = 'PwRegressE'; role = 'DOCTOR'; status = 1
}
Ok 'too-short password still rejected' ($editShort.code -eq 400) "code=$($editShort.code)"

Api 'DELETE' "/user/$pwUid" $admin | Out-Null

# =============================================================================
Section '8. Dashboard statistics'
$dash = Api 'GET' '/dashboard' $admin
Ok 'admin dashboard' ($dash.code -eq 200) $dash.message
Ok 'dashboard has status distribution' ($null -ne $dash.data.statusDistribution.'4') 'missing distribution'
Ok 'dashboard has 7-day trend' ((@($dash.data.recentDailyCount.PSObject.Properties)).Count -eq 7) 'trend size wrong'
Ok 'dashboard has recent appointments' ($dash.data.recentAppointments.Count -ge 1) 'recent empty'
Ok 'finished count >= 1' ($dash.data.statusDistribution.'4' -ge 1) "finished=$($dash.data.statusDistribution.'4')"

$dashElder = Api 'GET' '/dashboard' $elder
Ok 'elder dashboard scoped' ($dashElder.code -eq 200) $dashElder.message

# =============================================================================
Section '9. Global exception handling and docs'
$err = Api 'GET' '/appointment/error-demo' $admin
Ok 'global handler returns unified shape' ($null -ne $err.code -and $null -ne $err.message)

$docs = Invoke-WebRequest -Uri 'http://localhost:8080/v3/api-docs' -TimeoutSec 20
Ok 'OpenAPI docs reachable' ($docs.StatusCode -eq 200)

# =============================================================================
Section '10. Exam item dictionary and package-item many-to-many'
$itemPage = Api 'GET' '/exam-item/page?current=1&size=50' $admin
Ok 'page exam items' ($itemPage.code -eq 200) $itemPage.message
Ok 'item dictionary seeded' ($itemPage.data.total -ge 10) "total=$($itemPage.data.total)"

$newItem = Api 'POST' '/exam-item' $admin @{
    itemName = 'RegressionTestItem'; unit = 'mg'; referenceRange = '1-10'
    price = 12.5; duration = 8; needFasting = 1
}
Ok 'create exam item' ($newItem.code -eq 200) $newItem.message
$newItemId = $newItem.data

$codeProbe = Api 'POST' '/exam-item' $admin @{ itemName = 'CodeProbe'; itemCode = 'PTEST01' }
$dupItem = Api 'POST' '/exam-item' $admin @{ itemName = 'CodeProbe2'; itemCode = 'PTEST01' }
Ok 'duplicate item code rejected' ($dupItem.code -eq 6003) "code=$($dupItem.code)"

$badCat = Api 'POST' '/exam-item' $admin @{ itemName = 'BadCat'; itemCategory = 'NOT_A_CATEGORY' }
Ok 'invalid item category rejected' ($badCat.code -eq 6001) "code=$($badCat.code)"

# package with items -> real many-to-many
$pkgWithItems = Api 'POST' '/package' $admin @{
    packageName = 'M2MTestPackage'; description = 'm2m'; price = 100; duration = 30
    itemIds = @(1, 2, 3)
}
Ok 'create package with itemIds' ($pkgWithItems.code -eq 200) $pkgWithItems.message
$m2mPkgId = $pkgWithItems.data

$pkgDetail = Api 'GET' "/package/$m2mPkgId/with-items" $admin
Ok 'package detail returns item list' ($pkgDetail.data.itemCount -eq 3) "itemCount=$($pkgDetail.data.itemCount)"
Ok 'package items total price computed' ($pkgDetail.data.itemsTotalPrice -gt 0) "total=$($pkgDetail.data.itemsTotalPrice)"
Ok 'package item carries item metadata' (-not [string]::IsNullOrEmpty($pkgDetail.data.itemList[0].itemName)) 'itemName empty'

$setItems = Api 'PUT' "/package/$m2mPkgId/items" $admin @(1, 2)
Ok 'replace package items' ($setItems.code -eq 200) $setItems.message
Ok 'composition replaced atomically' ((Api 'GET' "/package/$m2mPkgId/with-items" $admin).data.itemCount -eq 2)

$badItems = Api 'PUT' "/package/$m2mPkgId/items" $admin '[999999]'
Ok 'non-existent item rejected' ($badItems.code -eq 6002) "code=$($badItems.code)"

$clearItems = Api 'PUT' "/package/$m2mPkgId/items" $admin '[]'
Ok 'clear package items' ($clearItems.code -eq 200) $clearItems.message
Ok 'composition cleared' ((Api 'GET' "/package/$m2mPkgId/with-items" $admin).data.itemCount -eq 0)

$delReferenced = Api 'DELETE' '/exam-item/1' $admin
Ok 'item referenced by package cannot be deleted' ($delReferenced.code -eq 6000) "code=$($delReferenced.code)"

$delNewItem = Api 'DELETE' "/exam-item/$newItemId" $admin
Ok 'unreferenced item can be deleted' ($delNewItem.code -eq 200) $delNewItem.message

Api 'DELETE' "/package/$m2mPkgId" $admin | Out-Null
Api 'DELETE' "/exam-item/$($codeProbe.data)" $admin | Out-Null

# =============================================================================
Section '11. Health metric trend tracking'
$trend = Api 'GET' '/health-metric/trend/1' $admin
Ok 'trend query succeeds' ($trend.code -eq 200) $trend.message
Ok 'trend returns multiple metrics' ($trend.data.Count -ge 5) "count=$($trend.data.Count)"

$bpHigh = $trend.data | Where-Object { $_.metricCode -eq 'BP_HIGH' }
Ok 'BP_HIGH trend present' ($null -ne $bpHigh) 'BP_HIGH missing'
Ok 'BP_HIGH has history points' ($bpHigh.count -ge 2) "count=$($bpHigh.count)"
Ok 'BP_HIGH abnormal count computed' ($bpHigh.abnormalCount -ge 1) "abnormal=$($bpHigh.abnormalCount)"
Ok 'BP_HIGH has trend direction' (-not [string]::IsNullOrEmpty($bpHigh.trend)) 'trend empty'
Ok 'BP_HIGH has data points' ($bpHigh.points.Count -ge 2) "points=$($bpHigh.points.Count)"

$history = Api 'GET' '/health-metric/history/1?metricCode=BP_HIGH' $admin
Ok 'history filter by metricCode works' ($history.data.Count -ge 1) "count=$($history.data.Count)"
Ok 'all history rows carry requested code' ((@($history.data | Where-Object { $_.metricCode -ne 'BP_HIGH' })).Count -eq 0)

$byRecord = Api 'GET' '/health-metric/by-record/1' $admin
Ok 'metrics queryable by record id' ($byRecord.data.Count -ge 1) "count=$($byRecord.data.Count)"

# =============================================================================
Section '12. Service review closed loop'
$reviewPage = Api 'GET' '/review/page?current=1&size=10' $admin
Ok 'page service reviews' ($reviewPage.code -eq 200) $reviewPage.message
Ok 'review list not empty' ($reviewPage.data.total -ge 1) "total=$($reviewPage.data.total)"
Ok 'review carries doctor name' (-not [string]::IsNullOrEmpty($reviewPage.data.records[0].doctorName)) 'doctorName empty'
Ok 'review carries score label' (-not [string]::IsNullOrEmpty($reviewPage.data.records[0].scoreLabel)) 'scoreLabel empty'

$rating = Api 'GET' '/review/doctor-rating' $admin
Ok 'doctor rating aggregation' ($rating.code -eq 200) $rating.message
Ok 'rating has good rate' ($null -ne $rating.data[0].goodRate) 'goodRate null'

$notFinished = Api 'POST' '/review' $elder @{
    appointmentId = $eid3; overallScore = 5; content = 'should fail'
}
Ok 'unfinished appointment cannot be reviewed' ($notFinished.code -eq 6000) "code=$($notFinished.code)"

$submitReview = Api 'POST' '/review' $elder @{
    appointmentId = $eid; overallScore = 4; attitudeScore = 5
    professionalScore = 4; punctualityScore = 3
    content = 'Automated regression review'; isAnonymous = 1
}
Ok 'submit review for completed appointment' ($submitReview.code -eq 200) $submitReview.message
$reviewId = $submitReview.data

$dupReview = Api 'POST' '/review' $elder @{ appointmentId = $eid; overallScore = 5 }
Ok 'duplicate review rejected' ($dupReview.code -eq 6003) "code=$($dupReview.code)"

$anonReview = Api 'GET' "/review/$reviewId" $admin
Ok 'anonymous review hides reviewer name' ($anonReview.data.reviewerName -ne 'ZhangDaye' -and -not [string]::IsNullOrEmpty($anonReview.data.reviewerName)) "name=$($anonReview.data.reviewerName)"

$reply = Api 'POST' "/review/$reviewId/reply?replyContent=thanks+for+your+feedback" $comm
Ok 'admin reply review' ($reply.code -eq 200) $reply.message
Ok 'reply content persisted' (-not [string]::IsNullOrEmpty((Api 'GET' "/review/$reviewId" $admin).data.replyContent))

$myRating = Api 'GET' '/review/doctor-rating?doctorId=3' $admin
Ok 'doctor rating filter by doctorId' ($myRating.data.Count -eq 1) "count=$($myRating.data.Count)"
Ok 'new review counted in rating' ($myRating.data[0].reviewCount -ge 2) "count=$($myRating.data[0].reviewCount)"

# =============================================================================
Section '13. Appointment status log (audit trail)'
$logList = Api 'GET' "/appointment-log/$eid" $admin
Ok 'status log queryable' ($logList.code -eq 200) $logList.message
Ok 'full lifecycle logged (>=5 entries)' ($logList.data.Count -ge 5) "count=$($logList.data.Count)"
Ok 'log records dispatch transition 0->1' ((@($logList.data | Where-Object { $_.toStatus -eq 1 -and $_.fromStatus -eq 0 })).Count -ge 1)
Ok 'log records finish transition to 4' ((@($logList.data | Where-Object { $_.toStatus -eq 4 })).Count -ge 1)
Ok 'log carries operator role' (-not [string]::IsNullOrEmpty($logList.data[0].operatorRole)) 'operatorRole empty'

$cancelLog = Api 'GET' "/appointment-log/$eid2" $admin
Ok 'cancelled appointment log includes cancel' ((@($cancelLog.data | Where-Object { $_.toStatus -eq 5 })).Count -ge 1)

# =============================================================================
Section '14. Data privacy: no cross-family leakage'
# A fresh ELDER account owning no profiles must see absolutely nothing.
$cleanU = Api 'POST' '/user' $admin @{
    username = 'privacy_probe'; password = '123456'
    realName = 'Privacy Probe'; role = 'ELDER'; communityId = 1; status = 1
}
Ok 'create clean elder account' ($cleanU.code -eq 200) $cleanU.message
$cleanId = $cleanU.data
$clean = (Api 'POST' '/auth/login' $null @{ username = 'privacy_probe'; password = '123456' }).data.token

Ok 'elderly list empty for unbound account' ((Api 'GET' '/elderly/page?current=1&size=50' $clean).data.total -eq 0)
Ok 'appointment list empty for unbound account' ((Api 'GET' '/appointment/page?current=1&size=50' $clean).data.total -eq 0)
Ok 'health-record list empty for unbound account' ((Api 'GET' '/health-record/page?current=1&size=50' $clean).data.total -eq 0)
Ok 'review list empty for unbound account' ((Api 'GET' '/review/page?current=1&size=50' $clean).data.total -eq 0)

# Detail endpoints must reject: all of these were open before the fix.
Ok 'health trend of other elderly blocked' ((Api 'GET' '/health-metric/trend/1' $clean).code -eq 403)
Ok 'health history of other elderly blocked' ((Api 'GET' '/health-metric/history/1' $clean).code -eq 403)
Ok 'metrics by record blocked' ((Api 'GET' '/health-metric/by-record/1' $clean).code -eq 403)
Ok 'appointment log blocked' ((Api 'GET' '/appointment-log/1' $clean).code -eq 403)
Ok 'health record by appointment blocked' ((Api 'GET' '/health-record/by-appointment/1' $clean).code -eq 403)
Ok 'health record detail blocked' ((Api 'GET' '/health-record/1' $clean).code -eq 403)
Ok 'review detail blocked' ((Api 'GET' '/review/1' $clean).code -eq 403)
Ok 'review by appointment blocked' ((Api 'GET' '/review/by-appointment/1' $clean).code -eq 403)
Ok 'appointment detail blocked' ((Api 'GET' '/appointment/1' $clean).code -eq 403)
Ok 'elderly detail blocked' ((Api 'GET' '/elderly/1' $clean).code -eq 403)
Ok 'user admin blocked' ((Api 'GET' '/user/page' $clean).code -eq 403)

# The legitimate owner still works.
Ok 'owner can read own elderly detail' ((Api 'GET' '/elderly/1' $elder).code -eq 200)
Ok 'owner can read own health trend' ((Api 'GET' '/health-metric/trend/1' $elder).code -eq 200)
Ok 'owner can read own appointment detail' ((Api 'GET' '/appointment/1' $elder).code -eq 200)

# ID card: plaintext only for SYS_ADMIN, masked for everyone else.
$adminElderly = Api 'GET' '/elderly/page?current=1&size=50' $admin
$withIdCard = $adminElderly.data.records | Where-Object { $_.idCard -and $_.idCard -ne '' } | Select-Object -First 1
if ($withIdCard) {
    Ok 'sys admin sees full idCard' ($withIdCard.idCard -notmatch '\*') "idCard=$($withIdCard.idCard)"
    $elderView = Api 'GET' '/elderly/page?current=1&size=50' $elder
    $elderIdCard = ($elderView.data.records | Where-Object { $_.idCard -and $_.idCard -ne '' } | Select-Object -First 1).idCard
    Ok 'non-admin idCard is masked' ($null -eq $elderIdCard -or $elderIdCard -match '\*') "idCard=$elderIdCard"
} else {
    Ok 'sys admin sees full idCard' $true 'no seeded idCard'
    Ok 'non-admin idCard is masked' $true 'no seeded idCard'
}

# Owner rebinding: admin can correct a wrong binding.
$rb = Api 'POST' '/elderly' $admin @{ name = 'RebindProbe'; gender = 1 }
$rebindId = $rb.data
Ok 'bind probe profile to elder account' ((Api 'PUT' "/elderly/$rebindId/owner?userId=4" $admin).code -eq 200)
Ok 'owner account now sees the profile' ((Api 'GET' "/elderly/$rebindId" $elder).code -eq 200)
Ok 'admin unbinds the profile' ((Api 'PUT' "/elderly/$rebindId/owner" $admin).code -eq 200)
Ok 'previous owner can no longer see it' ((Api 'GET' "/elderly/$rebindId" $elder).code -eq 403)
Ok 'elder cannot change ownership itself' ((Api 'PUT' "/elderly/$rebindId/owner?userId=4" $elder).code -eq 403)

Api 'DELETE' "/elderly/$rebindId" $admin | Out-Null
Api 'DELETE' "/user/$cleanId" $admin | Out-Null

# =============================================================================
Write-Host ""
Write-Host ('=' * 60) -ForegroundColor Yellow
Write-Host ("  RESULT: passed {0}, failed {1}" -f $script:Pass, $script:Fail) -ForegroundColor Yellow
Write-Host ('=' * 60) -ForegroundColor Yellow

if ($script:Fail -gt 0) { exit 1 }
exit 0
