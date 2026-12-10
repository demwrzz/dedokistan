--!strict
-- Player data (server only): coins, wins, owned shop items, equipped cosmetics, best time.
-- Loaded once on join, autosaved, saved on leave and on shutdown.
-- If loading fails we never save over the old data (prevents wiping progress).

local Players = game:GetService("Players")
local RunService = game:GetService("RunService")
local DataStoreService = game:GetService("DataStoreService")
local HttpService = game:GetService("HttpService")
local ReplicatedStorage = game:GetService("ReplicatedStorage")

local Katalog = require(ReplicatedStorage:WaitForChild("Katalog"))

export type Gorev = { id: string, p: number, al: boolean }

export type Profil = {
	coins: number,
	wins: number,
	best: number, -- best finish time in seconds (0 = none)
	owned: { [string]: boolean },
	trail: string?,
	aura: string?,
	perks: { [string]: boolean },
	weapon: string?,
	kills: number,
	gunlukGun: number, -- last UTC day the daily reward was claimed
	seri: number, -- daily streak
	gorevGun: number,
	gorevler: { Gorev },
	yuklendi: boolean,
	kirli: boolean,
}

local depo = DataStoreService:GetDataStore("DedokistanTower_v2")
local eskiDepo = DataStoreService:GetDataStore("DedokistanKule_v1") -- old: wins only
local siralama = DataStoreService:GetOrderedDataStore("DedokistanTowerWins_v2")

local profiller: { [Player]: Profil } = {}
local Veri = {}

-- Daily quests: 3 random ones every UTC day.
-- kind "max" = progress is the best value reached, otherwise it adds up.
local GOREVLER: { [string]: { text: string, kind: string, hedef: number, odul: number, max: boolean? } } = {
	floor5 = { text = "Reach floor 5", kind = "floor", hedef = 5, odul = 80, max = true },
	floor8 = { text = "Reach the top floor", kind = "floor", hedef = 8, odul = 150, max = true },
	coins5 = { text = "Grab 5 floating coins", kind = "coin", hedef = 5, odul = 100 },
	coins12 = { text = "Grab 12 floating coins", kind = "coin", hedef = 12, odul = 200 },
	finish1 = { text = "Beat the tower", kind = "finish", hedef = 1, odul = 200 },
	finish3 = { text = "Beat the tower 3 times", kind = "finish", hedef = 3, odul = 500 },
	kills3 = { text = "Eliminate 3 players", kind = "kill", hedef = 3, odul = 150 },
	kills10 = { text = "Eliminate 10 players", kind = "kill", hedef = 10, odul = 400 },
	floors25 = { text = "Climb 25 floors in total", kind = "floors", hedef = 25, odul = 150 },
	rounds3 = { text = "Play 3 full rounds", kind = "round", hedef = 3, odul = 90 },
}
local GOREV_IDS = {}
for id in GOREVLER do
	table.insert(GOREV_IDS, id)
end
table.sort(GOREV_IDS)
local GUNLUK = { 50, 75, 100, 150, 200, 300, 500 } -- 7 day streak cycle

local function bugun(): number
	return os.time() // 86400
end

local function gorevleriYenile(pr: Profil)
	local g = bugun()
	if pr.gorevGun == g and #pr.gorevler == 3 then
		return
	end
	pr.gorevGun = g
	pr.gorevler = {}
	local rng = Random.new(g * 7919 + #GOREV_IDS)
	local havuz = table.clone(GOREV_IDS)
	local turler: { [string]: boolean } = {}
	while #pr.gorevler < 3 and #havuz > 0 do
		local id = table.remove(havuz, rng:NextInteger(1, #havuz)) :: string
		local kind = GOREVLER[id].kind
		if not turler[kind] then
			turler[kind] = true
			table.insert(pr.gorevler, { id = id, p = 0, al = false })
		end
	end
	pr.kirli = true
end

local function dene<T>(f: () -> T): (boolean, T?)
	for i = 1, 3 do
		local ok, sonuc = pcall(f)
		if ok then
			return true, sonuc
		end
		warn("[Data] attempt " .. i .. " failed: " .. tostring(sonuc))
		task.wait(i * 1.5)
	end
	return false, nil
end

local function csv(t: { [string]: boolean }): string
	local l = {}
	for k, v in t do
		if v then
			table.insert(l, k)
		end
	end
	table.sort(l)
	return table.concat(l, ",")
end

-- Everything the client may know about its own profile goes into attributes / leaderstats.
local function yansit(p: Player, pr: Profil)
	local ls = p:FindFirstChild("leaderstats")
	if ls then
		local c = ls:FindFirstChild("Coins")
		if c and c:IsA("IntValue") then
			c.Value = pr.coins
		end
		local w = ls:FindFirstChild("Wins")
		if w and w:IsA("IntValue") then
			w.Value = pr.wins
		end
	end
	p:SetAttribute("Owned", csv(pr.owned))
	p:SetAttribute("Perks", csv(pr.perks))
	p:SetAttribute("Trail", pr.trail or "")
	p:SetAttribute("Aura", pr.aura or "")
	p:SetAttribute("Best", pr.best)
	p:SetAttribute("Weapon", pr.weapon or "")
	p:SetAttribute("Kills", pr.kills)
	local g = bugun()
	p:SetAttribute("DailyReady", pr.gunlukGun ~= g)
	p:SetAttribute("DailyStreak", if pr.gunlukGun >= g - 1 then pr.seri else 0)
	local liste = {}
	for _, q in pr.gorevler do
		local d = GOREVLER[q.id]
		if d then
			table.insert(liste, { id = q.id, text = d.text, p = math.min(q.p, d.hedef), goal = d.hedef, reward = d.odul, claimed = q.al })
		end
	end
	p:SetAttribute("Quests", HttpService:JSONEncode(liste))
	p:SetAttribute("DataLoaded", pr.yuklendi)
end

local function sayi(x: unknown, enCok: number): number
	if typeof(x) ~= "number" or x ~= x then
		return 0
	end
	return math.clamp(math.floor(x), 0, enCok)
end

local function coz(ham: unknown): Profil
	local pr: Profil = {
		coins = 0, wins = 0, best = 0, owned = {}, trail = nil, aura = nil, perks = {},
		weapon = nil, kills = 0, gunlukGun = 0, seri = 0, gorevGun = 0, gorevler = {},
		yuklendi = true, kirli = false,
	}
	if typeof(ham) == "table" then
		local t = ham :: any
		pr.coins = sayi(t.c, 1e9)
		pr.wins = sayi(t.w, 1e7)
		pr.best = sayi(t.b, 1e6)
		if typeof(t.o) == "table" then
			for _, id in t.o do
				if typeof(id) == "string" and Katalog.byId[id] then
					pr.owned[id] = true
				end
			end
		end
		if typeof(t.t) == "string" and pr.owned[t.t] then
			pr.trail = t.t
		end
		if typeof(t.a) == "string" and pr.owned[t.a] then
			pr.aura = t.a
		end
		if typeof(t.wp) == "string" and pr.owned[t.wp] then
			pr.weapon = t.wp
		end
		pr.kills = sayi(t.k, 1e8)
		pr.gunlukGun = sayi(t.dd, 1e7)
		pr.seri = sayi(t.ds, 1e6)
		pr.gorevGun = sayi(t.qd, 1e7)
		if typeof(t.q) == "table" then
			for _, q in t.q do
				if typeof(q) == "table" and typeof(q.i) == "string" and GOREVLER[q.i] and #pr.gorevler < 3 then
					table.insert(pr.gorevler, { id = q.i, p = sayi(q.p, 1e6), al = q.a == true })
				end
			end
		end
		if typeof(t.p) == "table" then
			for _, id in t.p do
				if typeof(id) == "string" and pr.owned[id] then
					pr.perks[id] = true
				end
			end
		end
	end
	-- the free trail is always owned
	pr.owned[Katalog.defaultTrail] = true
	return pr
end

local function paketle(pr: Profil): { [string]: any }
	local o, ps = {}, {}
	for id in pr.owned do
		table.insert(o, id)
	end
	for id in pr.perks do
		table.insert(ps, id)
	end
	local q = {}
	for _, g in pr.gorevler do
		table.insert(q, { i = g.id, p = g.p, a = g.al })
	end
	return {
		c = pr.coins, w = pr.wins, b = pr.best, o = o, t = pr.trail, a = pr.aura, p = ps,
		wp = pr.weapon, k = pr.kills, dd = pr.gunlukGun, ds = pr.seri, qd = pr.gorevGun, q = q,
	}
end

function Veri.al(p: Player): Profil?
	return profiller[p]
end

function Veri.kaydet(p: Player)
	local pr = profiller[p]
	if not pr or not pr.yuklendi or not pr.kirli then
		return
	end
	pr.kirli = false
	local veri = paketle(pr)
	local ok = dene(function()
		return depo:SetAsync("u" .. p.UserId, veri)
	end)
	if not ok then
		pr.kirli = true
	end
	if pr.wins > 0 then
		dene(function()
			return siralama:SetAsync(tostring(p.UserId), pr.wins)
		end)
	end
end

function Veri.degistir(p: Player, f: (Profil) -> ())
	local pr = profiller[p]
	if not pr then
		return
	end
	f(pr)
	pr.kirli = true
	yansit(p, pr)
end

-- Adds coins. Coin Magnet doubles it. Returns the amount actually added.
function Veri.paraEkle(p: Player, miktar: number): number
	local pr = profiller[p]
	if not pr or miktar <= 0 then
		return 0
	end
	if pr.perks.perk_coins then
		miktar *= 2
	end
	miktar = math.floor(miktar)
	Veri.degistir(p, function(x)
		x.coins = math.min(x.coins + miktar, 1e9)
	end)
	return miktar
end

-- Quest progress. kind: floor | coin | finish | kill | floors | round
function Veri.gorev(p: Player, kind: string, deger: number)
	local pr = profiller[p]
	if not pr then
		return
	end
	gorevleriYenile(pr)
	local degisti = false
	for _, q in pr.gorevler do
		local d = GOREVLER[q.id]
		if d and d.kind == kind and not q.al and q.p < d.hedef then
			q.p = if d.max then math.max(q.p, deger) else q.p + deger
			degisti = true
		end
	end
	if degisti then
		pr.kirli = true
		yansit(p, pr)
	end
end

-- Claim a finished quest. Returns the reward (0 = nothing).
function Veri.gorevAl(p: Player, id: string): number
	local pr = profiller[p]
	if not pr or not pr.yuklendi then
		return 0
	end
	gorevleriYenile(pr)
	for _, q in pr.gorevler do
		local d = GOREVLER[q.id]
		if q.id == id and d and not q.al and q.p >= d.hedef then
			q.al = true
			pr.coins += d.odul
			pr.kirli = true
			yansit(p, pr)
			return d.odul
		end
	end
	return 0
end

-- Claim the daily reward. Returns (reward, streak) or (0, 0).
function Veri.gunluk(p: Player): (number, number)
	local pr = profiller[p]
	if not pr or not pr.yuklendi then
		return 0, 0
	end
	local g = bugun()
	if pr.gunlukGun == g then
		return 0, 0
	end
	pr.seri = if pr.gunlukGun == g - 1 then pr.seri + 1 else 1
	pr.gunlukGun = g
	local odul = GUNLUK[(pr.seri - 1) % #GUNLUK + 1]
	pr.coins += odul
	pr.kirli = true
	yansit(p, pr)
	return odul, pr.seri
end

function Veri.siralama(): OrderedDataStore
	return siralama
end

local function yukle(p: Player)
	local ls = p:FindFirstChild("leaderstats")
	if not ls then
		ls = Instance.new("Folder")
		ls.Name = "leaderstats"
		ls.Parent = p
	end
	for _, ad in { "Wins", "Coins" } do
		if not ls:FindFirstChild(ad) then
			local v = Instance.new("IntValue")
			v.Name = ad
			v.Parent = ls
		end
	end
	local ok, ham = dene(function()
		return depo:GetAsync("u" .. p.UserId)
	end)
	if not p.Parent then
		return
	end
	local pr: Profil
	if ok then
		pr = coz(ham)
		if ham == nil then
			-- carry wins over from the first version of the game
			local ok2, eski = dene(function()
				return eskiDepo:GetAsync("u" .. p.UserId)
			end)
			if ok2 and typeof(eski) == "number" then
				pr.wins = sayi(eski, 1e7)
				pr.kirli = true
			end
		end
		if not pr.trail then
			pr.trail = Katalog.defaultTrail
		end
	else
		pr = coz(nil)
		pr.yuklendi = false -- play normally, but never save
	end
	gorevleriYenile(pr)
	profiller[p] = pr
	yansit(p, pr)
	p:SetAttribute("ProfileReady", true)
end

Players.PlayerAdded:Connect(yukle)
for _, p in Players:GetPlayers() do
	task.spawn(yukle, p)
end

Players.PlayerRemoving:Connect(function(p)
	Veri.kaydet(p)
	profiller[p] = nil
end)

-- autosave
task.spawn(function()
	while true do
		task.wait(90)
		for p, pr in profiller do
			if pr.gorevGun ~= bugun() then
				gorevleriYenile(pr)
				yansit(p, pr)
			end
		end
		for _, p in Players:GetPlayers() do
			task.spawn(Veri.kaydet, p)
		end
	end
end)

game:BindToClose(function()
	if RunService:IsStudio() then
		return
	end
	local bekleyen = 0
	for _, p in Players:GetPlayers() do
		bekleyen += 1
		task.spawn(function()
			Veri.kaydet(p)
			bekleyen -= 1
		end)
	end
	local bas = os.clock()
	while bekleyen > 0 and os.clock() - bas < 25 do
		task.wait(0.2)
	end
end)

return Veri
