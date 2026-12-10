--!strict
-- DEDOKİSTAN KULESİ (sunucu)
-- Rastgele katlardan oluşan bir kule. Kontrol noktası yok: düşen en alttan başlar.
-- Her tur süreli; süre bitince kule yeniden karılır. Tepeye çıkan "Kazanma" alır.
-- Limited giydirme (DenemeOdasi) aynen çalışır: uygulamadan gelen eşyalarla tırmanırsın.
-- Tüm kararlar sunucuda: ölüm, bitiş ve kazanma sunucu tarafından denetlenir.

local Players = game:GetService("Players")
local Lighting = game:GetService("Lighting")
local RunService = game:GetService("RunService")
local TweenService = game:GetService("TweenService")
local ReplicatedStorage = game:GetService("ReplicatedStorage")
local CollectionService = game:GetService("CollectionService")
local DataStoreService = game:GetService("DataStoreService")

local KAT_SAYISI = 8
local KAT_YUKSEKLIK = 18
local TUR_SURESI = 7 * 60
local YARICAP = 13 -- spiral yolun yarıçapı
local KUYU = 44 -- kule kuyusunun genişliği

-- ------------------------------------------------------------------ ortak durum
local kule = Instance.new("Folder")
kule.Name = "Kule"
kule:SetAttribute("Bitis", 0)
kule:SetAttribute("KatSayisi", KAT_SAYISI)
kule:SetAttribute("KatYukseklik", KAT_YUKSEKLIK)
kule:SetAttribute("Katlar", "")
local duyuru = Instance.new("RemoteEvent") -- yalnızca sunucu -> istemci
duyuru.Name = "Duyuru"
duyuru.Parent = kule
kule.Parent = ReplicatedStorage

local sabit = Instance.new("Folder")
sabit.Name = "Lobi"
sabit.Parent = workspace

local katlar: Folder? = nil
local olumler: { BasePart } = {}
local bitisParcasi: BasePart? = nil
local hareketliler: { (number) -> () } = {}
local tur = 0

-- ------------------------------------------------------------------ yardımcılar
local function parca(ad: string, boyut: Vector3, konum: CFrame, renk: Color3, malzeme: Enum.Material?, ebeveyn: Instance): Part
	local p = Instance.new("Part")
	p.Name = ad
	p.Anchored = true
	p.Size = boyut
	p.CFrame = konum
	p.Color = renk
	p.Material = malzeme or Enum.Material.SmoothPlastic
	p.TopSurface = Enum.SurfaceType.Smooth
	p.BottomSurface = Enum.SurfaceType.Smooth
	p.Parent = ebeveyn
	return p
end

local function isik(p: BasePart, renk: Color3, menzil: number, parlaklik: number)
	local l = Instance.new("PointLight")
	l.Color = renk
	l.Range = menzil
	l.Brightness = parlaklik
	l.Parent = p
end

local KIRMIZI = Color3.fromRGB(255, 40, 60)
local MOR = Color3.fromRGB(124, 92, 255)
local CAMGOBEGI = Color3.fromRGB(60, 220, 255)
local ALTIN = Color3.fromRGB(255, 214, 90)

-- ------------------------------------------------------------------ lobi (sabit)
parca("Zemin", Vector3.new(220, 2, 220), CFrame.new(0, -1, 0), Color3.fromRGB(26, 26, 36), Enum.Material.Slate, sabit)
local kuyuZemin = parca("KuyuZemin", Vector3.new(KUYU, 0.2, KUYU), CFrame.new(0, 0.05, 0), Color3.fromRGB(40, 38, 58), Enum.Material.Marble, sabit)
isik(kuyuZemin, MOR, 30, 1)

local dogus = Instance.new("SpawnLocation")
dogus.Name = "Dogus"
dogus.Anchored = true
dogus.Size = Vector3.new(10, 0.4, 6)
dogus.CFrame = CFrame.new(0, 0.2, 14)
dogus.Color = MOR
dogus.Material = Enum.Material.Neon
dogus.Transparency = 0.3
dogus.Duration = 0
dogus.Neutral = true
dogus.Parent = sabit

-- Kuyu duvarları (cam), tepeye kadar
local tepeY = KAT_SAYISI * KAT_YUKSEKLIK
local duvarY = tepeY + 30
for _, d in { { 0, KUYU / 2, KUYU + 2, 1 }, { 0, -KUYU / 2, KUYU + 2, 1 }, { KUYU / 2, 0, 1, KUYU }, { -KUYU / 2, 0, 1, KUYU } } do
	local w = parca("KuyuDuvar", Vector3.new(d[3], duvarY, d[4]), CFrame.new(d[1], duvarY / 2, d[2]), Color3.fromRGB(120, 110, 200), Enum.Material.Glass, sabit)
	w.Transparency = 0.82
end
-- Duvarlardaki kat çizgileri
for i = 1, KAT_SAYISI do
	local y = i * KAT_YUKSEKLIK
	for _, d in { { 0, KUYU / 2 - 0.6, KUYU, 0.3 }, { 0, -KUYU / 2 + 0.6, KUYU, 0.3 }, { KUYU / 2 - 0.6, 0, 0.3, KUYU }, { -KUYU / 2 + 0.6, 0, 0.3, KUYU } } do
		local c = parca("KatCizgi", Vector3.new(d[3], 0.25, d[4]), CFrame.new(d[1], y - 1.2, d[2]), Color3.fromHSV(i / KAT_SAYISI * 0.8, 0.6, 1), Enum.Material.Neon, sabit)
		c.CanCollide = false
	end
end

-- Tabela
do
	local tabela = parca("Tabela", Vector3.new(40, 10, 1), CFrame.new(0, 14, KUYU / 2 + 6) * CFrame.Angles(0, math.pi, 0), Color3.fromRGB(16, 16, 24), nil, sabit)
	local g = Instance.new("SurfaceGui")
	g.Face = Enum.NormalId.Back
	g.SizingMode = Enum.SurfaceGuiSizingMode.PixelsPerStud
	g.PixelsPerStud = 30
	g.LightInfluence = 0
	g.Parent = tabela
	local l = Instance.new("UIListLayout")
	l.HorizontalAlignment = Enum.HorizontalAlignment.Center
	l.VerticalAlignment = Enum.VerticalAlignment.Center
	l.Parent = g
	for _, s in { { "DEDOKİSTAN KULESİ", 0.55, Color3.new(1, 1, 1), Enum.Font.GothamBlack }, { "kontrol noktası yok · düşersen baştan · süre bitince kule değişir", 0.28, CAMGOBEGI, Enum.Font.GothamBold } } do
		local t = Instance.new("TextLabel")
		t.Size = UDim2.new(1, 0, s[2] :: number, 0)
		t.BackgroundTransparency = 1
		t.Text = s[1] :: string
		t.TextColor3 = s[3] :: Color3
		t.Font = s[4] :: Enum.Font
		t.TextScaled = true
		t.Parent = g
	end
	local kenar = parca("TabelaKenar", Vector3.new(41, 11, 0.6), CFrame.new(0, 14, KUYU / 2 + 6.6), MOR, Enum.Material.Neon, sabit)
	isik(kenar, MOR, 30, 1.5)
end

-- ------------------------------------------------------------------ kat yapıcıları
-- Her kat yerel uzayda kurulur: başlangıç (0, 0, +14), bitiş platformu (0, 18, -14).
-- Katlar 180° dönerek üst üste biner, böylece bir katın bitişi bir sonrakinin başlangıcı olur.
-- Kural: yol hep +x tarafından başlar ve +x tarafından biter (üst üste binen katlarda kafa çarpmasın).

type Kat = { cf: CFrame, klasor: Folder, renk: Color3 }

local function blok(k: Kat, ad: string, x: number, ust: number, z: number, sx: number, sz: number, renk: Color3?, malzeme: Enum.Material?): Part
	return parca(ad, Vector3.new(sx, 1, sz), k.cf * CFrame.new(x, ust - 0.5, z), renk or k.renk, malzeme or Enum.Material.SmoothPlastic, k.klasor)
end

local function olum(p: BasePart)
	p.Color = KIRMIZI
	p.Material = Enum.Material.Neon
	CollectionService:AddTag(p, "KuleOlum")
	table.insert(olumler, p)
end

-- Spiral yol: 1,5 tur dönerek 18 birim yükselir. Her nokta için cagri(i, x, ust, z, aci).
local function spiral(adim: number, cagri: (number, number, number, number, number) -> ())
	local bas, son = 0.7, 3 * math.pi - 0.7
	for i = 1, adim do
		local a = bas + (son - bas) * (i - 1) / (adim - 1)
		local ust = KAT_YUKSEKLIK * i / (adim + 1)
		cagri(i, math.sin(a) * YARICAP, ust, math.cos(a) * YARICAP, a)
	end
end

local function hareket(f: (number) -> ())
	table.insert(hareketliler, f)
end

local YAPICILAR: { { ad: string, kur: (Kat) -> () } } = {
	{
		ad = "Basamaklar",
		kur = function(k)
			spiral(12, function(i, x, ust, z)
				blok(k, "Basamak", x, ust, z, 4.5, 4.5, Color3.fromHSV((i / 12 * 0.3 + k.renk:ToHSV()) % 1, 0.55, 1))
			end)
		end,
	},
	{
		ad = "Lav şeritleri",
		kur = function(k)
			spiral(11, function(i, x, ust, z, a)
				local b = blok(k, "Tas", x, ust, z, 5, 5)
				if i % 2 == 0 then
					-- blokların yarısında yanan şerit: dikkatli bas
					local serit = parca("Lav", Vector3.new(1.8, 0.3, 5.02), b.CFrame * CFrame.Angles(0, a, 0) * CFrame.new(1.6, 0.62, 0), KIRMIZI, Enum.Material.Neon, k.klasor)
					olum(serit)
				end
			end)
		end,
	},
	{
		ad = "Kaybolan zemin",
		kur = function(k)
			spiral(12, function(i, x, ust, z)
				local b = blok(k, "Kaybolan", x, ust, z, 4.5, 4.5, CAMGOBEGI, Enum.Material.Glass)
				if i % 2 == 1 then
					local faz = (i % 4) * 0.8
					hareket(function(t)
						local acik = ((t + faz) % 3.2) < 2.2
						b.CanCollide = acik
						b.Transparency = if acik then 0.1 else 0.85
					end)
				end
			end)
		end,
	},
	{
		ad = "Buz pisti",
		kur = function(k)
			spiral(11, function(_, x, ust, z, a)
				local b = blok(k, "Buz", x, ust, z, 5.5, 3.6, Color3.fromRGB(190, 230, 255), Enum.Material.Ice)
				b.CFrame = b.CFrame * CFrame.Angles(0, a, 0)
				b.CustomPhysicalProperties = PhysicalProperties.new(0.9, 0.02, 0, 100, 1)
			end)
		end,
	},
	{
		ad = "Yürüyen bantlar",
		kur = function(k)
			spiral(11, function(i, x, ust, z, a)
				local b = blok(k, "Bant", x, ust, z, 6, 4, Color3.fromRGB(60, 60, 70), Enum.Material.DiamondPlate)
				b.CFrame = b.CFrame * CFrame.Angles(0, a, 0)
				-- yolun tersine iten bant (sabit parçanın hızı karakteri sürükler)
				local yon = (k.cf - k.cf.Position):VectorToWorldSpace(Vector3.new(-math.cos(a), 0, math.sin(a)))
				b.AssemblyLinearVelocity = yon * (if i % 2 == 0 then 9 else -6)
			end)
		end,
	},
	{
		ad = "Dönen kollar",
		kur = function(k)
			spiral(12, function(_, x, ust, z)
				blok(k, "Basamak", x, ust, z, 4.5, 4.5)
			end)
			local direk = parca("Direk", Vector3.new(4, KAT_YUKSEKLIK - 2, 4), k.cf * CFrame.new(0, KAT_YUKSEKLIK / 2 - 1, 0), Color3.fromRGB(30, 30, 40), Enum.Material.Metal, k.klasor)
			direk.Shape = Enum.PartType.Block
			for j, y in { 5.5, 12 } do
				local kol = parca("Kol", Vector3.new(30, 0.8, 0.8), k.cf * CFrame.new(0, y, 0), KIRMIZI, Enum.Material.Neon, k.klasor)
				kol.CanCollide = false
				olum(kol)
				local merkez = k.cf * CFrame.new(0, y, 0)
				local hiz = if j == 1 then 0.9 else -1.15
				hareket(function(t)
					kol.CFrame = merkez * CFrame.Angles(0, t * hiz, 0)
				end)
			end
		end,
	},
	{
		ad = "Kayan duvarlar",
		kur = function(k)
			spiral(11, function(_, x, ust, z)
				blok(k, "Basamak", x, ust, z, 5, 5)
			end)
			for j, y in { 3.5, 9, 14.5 } do
				local d = parca("Duvar", Vector3.new(1.2, 3.2, 24), k.cf * CFrame.new(0, y, 0), KIRMIZI, Enum.Material.Neon, k.klasor)
				d.CanCollide = false
				d.Transparency = 0.2
				olum(d)
				local faz = j * 1.7
				hareket(function(t)
					d.CFrame = k.cf * CFrame.new(math.sin(t * 0.8 + faz) * 17, y, 0)
				end)
			end
		end,
	},
	{
		ad = "Sivri taşlar",
		kur = function(k)
			spiral(13, function(i, x, ust, z)
				local b = blok(k, "Sivri", x, ust, z, 2.2, 2.2, nil, Enum.Material.Neon)
				b.Color = Color3.fromHSV(0.55 + i * 0.02, 0.7, 1)
			end)
		end,
	},
	{
		ad = "Zıplatıcılar",
		kur = function(k)
			spiral(11, function(i, x, ust, z)
				local b = blok(k, "Pad", x, ust, z, 5, 5)
				if i % 3 == 2 then
					b.Color = Color3.fromRGB(80, 255, 140)
					b.Material = Enum.Material.Neon
					b:SetAttribute("Ziplat", 60)
					CollectionService:AddTag(b, "KuleZiplat")
				end
			end)
		end,
	},
	{
		ad = "Tırmanış",
		kur = function(k)
			blok(k, "Basamak", 9, 1.5, 10, 5, 5)
			local truss = Instance.new("TrussPart")
			truss.Anchored = true
			truss.Size = Vector3.new(2, 12, 2)
			truss.CFrame = k.cf * CFrame.new(13, 6, 6)
			truss.Color = k.renk
			truss.Parent = k.klasor
			blok(k, "Sahanlik", 11, 12, 1, 6, 6)
			blok(k, "Basamak", 9, 15, -7.5, 4, 4)
			-- yan yolda kırmızı tuzak
			local tuzak = blok(k, "Tuzak", -8, 6, 0, 8, 8)
			olum(tuzak)
		end,
	},
	{
		ad = "İnce kirişler",
		kur = function(k)
			blok(k, "Kiris", 10.5, 0, 14, 11, 1.4)
			blok(k, "Kiris", 15, 3, 3, 1.4, 12)
			blok(k, "Basamak", 10, 6.5, -6, 3, 3)
			blok(k, "Kiris", -1, 6.5, -6, 18, 1.4)
			blok(k, "Basamak", -13, 10, -3, 3, 3)
			blok(k, "Basamak", -13, 13.5, 4, 3, 3)
			blok(k, "Kiris", -0.5, 13.5, 4, 21, 1.4)
			blok(k, "Basamak", 12, 15.5, -3, 3, 3)
			blok(k, "Basamak", 8, 17, -8, 3, 3)
		end,
	},
}

-- ------------------------------------------------------------------ kule kur
local function kuleKur()
	tur += 1
	if katlar then
		katlar:Destroy()
	end
	table.clear(olumler)
	table.clear(hareketliler)

	local f = Instance.new("Folder")
	f.Name = "Katlar"
	-- karıştır
	local sira = {}
	for i = 1, #YAPICILAR do
		sira[i] = i
	end
	local rng = Random.new()
	rng:Shuffle(sira)
	local adlar = {}
	for i = 1, KAT_SAYISI do
		local y = YAPICILAR[sira[(i - 1) % #sira + 1]]
		local kf = Instance.new("Folder")
		kf.Name = string.format("%02d_%s", i, y.ad)
		kf.Parent = f
		local k: Kat = {
			cf = CFrame.new(0, (i - 1) * KAT_YUKSEKLIK, 0) * CFrame.Angles(0, if i % 2 == 0 then math.pi else 0, 0),
			klasor = kf,
			renk = Color3.fromHSV((i / KAT_SAYISI * 0.75 + rng:NextNumber() * 0.1) % 1, 0.55, 1),
		}
		y.kur(k)
		-- bitiş platformu (bir sonraki katın başlangıcı)
		local son = blok(k, "Sahanlik", 0, KAT_YUKSEKLIK, -14, 10, 8, Color3.fromRGB(50, 48, 70), Enum.Material.Marble)
		parca("SahanlikKenar", Vector3.new(10.2, 0.2, 8.2), son.CFrame * CFrame.new(0, -0.45, 0), k.renk, Enum.Material.Neon, kf)
		table.insert(adlar, y.ad)
	end
	-- tepe: son sahanlığın yanında altın bitiş alanı ve kemer
	local yon = if KAT_SAYISI % 2 == 0 then 1 else -1
	local tepe = parca("Bitis", Vector3.new(KUYU - 2, 1, 8), CFrame.new(0, tepeY - 0.3, yon * 17), ALTIN, Enum.Material.Neon, f)
	tepe.Transparency = 0.1
	isik(tepe, ALTIN, 60, 3)
	for _, x in { -9, 9 } do
		parca("Kemer", Vector3.new(1.5, 12, 1.5), CFrame.new(x, tepeY + 6, yon * 17), ALTIN, Enum.Material.Neon, f)
	end
	local ust = parca("KemerUst", Vector3.new(19.5, 2.5, 1.5), CFrame.new(0, tepeY + 12, yon * 17), ALTIN, Enum.Material.Neon, f)
	do
		local g = Instance.new("SurfaceGui")
		g.Face = if yon == 1 then Enum.NormalId.Back else Enum.NormalId.Front
		g.LightInfluence = 0
		g.Parent = ust
		local t = Instance.new("TextLabel")
		t.Size = UDim2.fromScale(1, 1)
		t.BackgroundTransparency = 1
		t.Text = "🏆 BİTİŞ"
		t.TextScaled = true
		t.Font = Enum.Font.GothamBlack
		t.TextColor3 = Color3.fromRGB(60, 30, 0)
		t.Parent = g
	end
	bitisParcasi = tepe
	f.Parent = workspace
	katlar = f
	kule:SetAttribute("Katlar", table.concat(adlar, "|"))
	kule:SetAttribute("Bitis", workspace:GetServerTimeNow() + TUR_SURESI)
end

-- ------------------------------------------------------------------ oyuncular, kazanma kaydı
local kayit = DataStoreService:GetDataStore("DedokistanKule_v1")
local kazandi: { [Player]: number } = {} -- oyuncu -> bu turda bitirdiği tur
local girisZamani: { [Player]: number } = {}

local function istat(oyuncu: Player, ad: string): IntValue?
	local ls = oyuncu:FindFirstChild("leaderstats")
	local v = ls and ls:FindFirstChild(ad)
	return if v and v:IsA("IntValue") then v else nil
end

local function denenecek<T>(f: () -> T): (boolean, T?)
	for deneme = 1, 3 do
		local ok, s = pcall(f)
		if ok then
			return true, s
		end
		task.wait(deneme * 2)
	end
	return false, nil
end

Players.PlayerAdded:Connect(function(oyuncu)
	local ls = Instance.new("Folder")
	ls.Name = "leaderstats"
	local kat = Instance.new("IntValue")
	kat.Name = "Kat"
	kat.Parent = ls
	local kaz = Instance.new("IntValue")
	kaz.Name = "Kazanma"
	kaz.Parent = ls
	ls.Parent = oyuncu
	girisZamani[oyuncu] = os.clock()
	task.spawn(function()
		local ok, v = denenecek(function()
			return kayit:GetAsync("u" .. oyuncu.UserId)
		end)
		if ok and typeof(v) == "number" and oyuncu.Parent then
			kaz.Value += math.clamp(math.floor(v), 0, 1e7)
			oyuncu:SetAttribute("KayitYuklendi", true)
		elseif ok then
			oyuncu:SetAttribute("KayitYuklendi", true)
		end
	end)
end)

local function kaydet(oyuncu: Player)
	if not oyuncu:GetAttribute("KayitYuklendi") then
		return -- yüklenemediyse üzerine yazma (veri kaybını önle)
	end
	local v = istat(oyuncu, "Kazanma")
	if not v then
		return
	end
	local deger = v.Value
	denenecek(function()
		return kayit:UpdateAsync("u" .. oyuncu.UserId, function(eski)
			return math.max(if typeof(eski) == "number" then eski else 0, deger)
		end)
	end)
end

Players.PlayerRemoving:Connect(function(oyuncu)
	kaydet(oyuncu)
	kazandi[oyuncu] = nil
	girisZamani[oyuncu] = nil
end)
game:BindToClose(function()
	if RunService:IsStudio() then
		return
	end
	local bekleyen = 0
	for _, o in Players:GetPlayers() do
		bekleyen += 1
		task.spawn(function()
			kaydet(o)
			bekleyen -= 1
		end)
	end
	local bas = os.clock()
	while bekleyen > 0 and os.clock() - bas < 25 do
		task.wait(0.2)
	end
end)

-- ------------------------------------------------------------------ ölüm ve bitiş denetimi (sunucu)
local olumParam = OverlapParams.new()
olumParam.FilterType = Enum.RaycastFilterType.Include

local function kok(oyuncu: Player): (BasePart?, Humanoid?)
	local c = oyuncu.Character
	if not c then
		return nil, nil
	end
	local r = c:FindFirstChild("HumanoidRootPart")
	local h = c:FindFirstChildOfClass("Humanoid")
	if r and r:IsA("BasePart") and h and h.Health > 0 then
		return r, h
	end
	return nil, nil
end

local function bitirdi(oyuncu: Player)
	if kazandi[oyuncu] == tur then
		return
	end
	kazandi[oyuncu] = tur
	local v = istat(oyuncu, "Kazanma")
	if v then
		v.Value += 1
	end
	local kalan = (kule:GetAttribute("Bitis") :: number) - workspace:GetServerTimeNow()
	local sure = TUR_SURESI - math.max(0, kalan)
	duyuru:FireAllClients("bitti", oyuncu.DisplayName, math.floor(sure))
end

local sayac = 0
RunService.Heartbeat:Connect(function(dt)
	local t = workspace:GetServerTimeNow()
	for _, f in hareketliler do
		f(t)
	end
	sayac += dt
	if sayac < 0.1 then
		return
	end
	sayac = 0
	olumParam.FilterDescendantsInstances = olumler
	for _, oyuncu in Players:GetPlayers() do
		local r, h = kok(oyuncu)
		if r and h then
			local kutu = r.CFrame * CFrame.new(0, -0.9, 0)
			if #olumler > 0 and #workspace:GetPartBoundsInBox(kutu, Vector3.new(2.6, 5.6, 2.6), olumParam) > 0 then
				h.Health = 0
			end
			local kat = math.clamp(math.floor((r.Position.Y - 1) / KAT_YUKSEKLIK) + 1, 1, KAT_SAYISI)
			local ls = istat(oyuncu, "Kat")
			if ls and ls.Value ~= kat then
				ls.Value = kat
			end
			if bitisParcasi and r.Position.Y > tepeY + 1.5 and r.Position.Y < tepeY + 10 and h.FloorMaterial ~= Enum.Material.Air then
				bitirdi(oyuncu)
			end
		end
	end
end)

-- ------------------------------------------------------------------ tur döngüsü
kuleKur()
task.spawn(function()
	while true do
		task.wait(1)
		local kalan = (kule:GetAttribute("Bitis") :: number) - workspace:GetServerTimeNow()
		if kalan <= 0 then
			duyuru:FireAllClients("yeni")
			kuleKur()
			for _, o in Players:GetPlayers() do
				local c = o.Character
				if c then
					c:PivotTo(CFrame.new(math.random(-8, 8), 4, math.random(8, 16)))
				end
			end
		end
	end
end)

-- ------------------------------------------------------------------ ışıklandırma: kış gecesi
Lighting.ClockTime = 20.5
Lighting.Brightness = 2
Lighting.Ambient = Color3.fromRGB(46, 42, 70)
Lighting.OutdoorAmbient = Color3.fromRGB(80, 74, 120)
Lighting.EnvironmentDiffuseScale = 0.6
Lighting.EnvironmentSpecularScale = 0.8
local atmosfer = Instance.new("Atmosphere")
atmosfer.Density = 0.28
atmosfer.Color = Color3.fromRGB(120, 100, 200)
atmosfer.Decay = Color3.fromRGB(60, 40, 110)
atmosfer.Glare = 0.3
atmosfer.Haze = 1.2
atmosfer.Parent = Lighting
local parilti = Instance.new("BloomEffect")
parilti.Intensity = 0.7
parilti.Size = 24
parilti.Threshold = 1.6
parilti.Parent = Lighting
local renkDuz = Instance.new("ColorCorrectionEffect")
renkDuz.Contrast = 0.08
renkDuz.Saturation = 0.15
renkDuz.Parent = Lighting

-- Kuyu zemini yavaşça renk değiştirsin
TweenService:Create(kuyuZemin, TweenInfo.new(3, Enum.EasingStyle.Sine, Enum.EasingDirection.InOut, -1, true), {
	Color = Color3.fromRGB(30, 60, 90),
}):Play()
