--!strict
-- Player data (server only): coins, wins, owned shop items, equipped cosmetics, best time.
-- Loaded once on join, autosaved, saved on leave and on shutdown.
-- If loading fails we never save over the old data (prevents wiping progress).

local Players = game:GetService("Players")
local RunService = game:GetService("RunService")
local DataStoreService = game:GetService("DataStoreService")
local ReplicatedStorage = game:GetService("ReplicatedStorage")

local Katalog = require(ReplicatedStorage:WaitForChild("Katalog"))

export type Profil = {
	coins: number,
	wins: number,
	best: number, -- best finish time in seconds (0 = none)
	owned: { [string]: boolean },
	trail: string?,
	aura: string?,
	perks: { [string]: boolean },
	yuklendi: boolean,
	kirli: boolean,
}

local depo = DataStoreService:GetDataStore("DedokistanTower_v2")
local eskiDepo = DataStoreService:GetDataStore("DedokistanKule_v1") -- old: wins only
local siralama = DataStoreService:GetOrderedDataStore("DedokistanTowerWins_v2")

local profiller: { [Player]: Profil } = {}
local Veri = {}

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
	return { c = pr.coins, w = pr.wins, b = pr.best, o = o, t = pr.trail, a = pr.aura, p = ps }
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
