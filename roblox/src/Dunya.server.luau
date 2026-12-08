--!strict
-- DEDOKİSTAN · Deneme Odası dünyası: podyum, defile pisti, ışıklar ve küçük bir parkur.
-- Her şey kodla kurulur, böylece yer dosyası tek bir .rbxlx olarak kalır.

local Lighting = game:GetService("Lighting")
local TweenService = game:GetService("TweenService")

local MOR = Color3.fromRGB(124, 92, 255)
local CAMGOBEGI = Color3.fromRGB(60, 220, 255)
local PEMBE = Color3.fromRGB(255, 92, 170)
local ZEMIN = Color3.fromRGB(22, 22, 30)

local dunya = Instance.new("Folder")
dunya.Name = "Dunya"

local function parca(ad: string, boyut: Vector3, konum: CFrame, renk: Color3, malzeme: Enum.Material?, ebeveyn: Instance?): Part
	local p = Instance.new("Part")
	p.Name = ad
	p.Anchored = true
	p.Size = boyut
	p.CFrame = konum
	p.Color = renk
	p.Material = malzeme or Enum.Material.SmoothPlastic
	p.TopSurface = Enum.SurfaceType.Smooth
	p.BottomSurface = Enum.SurfaceType.Smooth
	p.Parent = ebeveyn or dunya
	return p
end

local function silindir(ad: string, cap: number, yukseklik: number, konum: Vector3, renk: Color3, malzeme: Enum.Material?): Part
	local p = parca(ad, Vector3.new(yukseklik, cap, cap), CFrame.new(konum) * CFrame.Angles(0, 0, math.rad(90)), renk, malzeme)
	p.Shape = Enum.PartType.Cylinder
	return p
end

local function isik(p: BasePart, renk: Color3, menzil: number, parlaklik: number)
	local l = Instance.new("PointLight")
	l.Color = renk
	l.Range = menzil
	l.Brightness = parlaklik
	l.Parent = p
end

-- Zemin
local zemin = parca("Zemin", Vector3.new(320, 2, 320), CFrame.new(0, -1, 0), ZEMIN, Enum.Material.Slate)
zemin.Color = Color3.fromRGB(28, 28, 38)
for i = -4, 4 do
	parca("Cizgi", Vector3.new(0.3, 0.05, 320), CFrame.new(i * 36, 0.03, 0), Color3.fromRGB(45, 45, 64), Enum.Material.Neon)
	parca("Cizgi", Vector3.new(320, 0.05, 0.3), CFrame.new(0, 0.03, i * 36), Color3.fromRGB(45, 45, 64), Enum.Material.Neon)
end

-- Ana podyum (doğuş noktası)
silindir("Podyum", 34, 2, Vector3.new(0, 1, 0), Color3.fromRGB(36, 34, 52), Enum.Material.Marble)
local halka = silindir("PodyumHalka", 35, 0.4, Vector3.new(0, 0.3, 0), MOR, Enum.Material.Neon)
isik(halka, MOR, 40, 2)
silindir("PodyumUst", 30, 0.2, Vector3.new(0, 2.05, 0), Color3.fromRGB(44, 42, 64), Enum.Material.Glass)

local dogus = Instance.new("SpawnLocation")
dogus.Name = "Dogus"
dogus.Anchored = true
dogus.Size = Vector3.new(8, 0.4, 8)
dogus.CFrame = CFrame.new(0, 2.2, 0)
dogus.Transparency = 1
dogus.CanCollide = false
dogus.Duration = 0
dogus.Neutral = true
dogus.Parent = dunya

-- Defile pisti
local pist = parca("Pist", Vector3.new(14, 1.6, 90), CFrame.new(0, 0.8, -62), Color3.fromRGB(240, 240, 248), Enum.Material.Marble)
for _, x in { -7.2, 7.2 } do
	local kenar = parca("PistKenar", Vector3.new(0.4, 1.7, 90), CFrame.new(x, 0.85, -62), CAMGOBEGI, Enum.Material.Neon)
	isik(kenar, CAMGOBEGI, 18, 1)
end
silindir("PistSonu", 24, 1.6, Vector3.new(0, 0.8, -112), Color3.fromRGB(240, 240, 248), Enum.Material.Marble)
local sonHalka = silindir("PistSonuHalka", 25, 0.3, Vector3.new(0, 0.2, -112), PEMBE, Enum.Material.Neon)
isik(sonHalka, PEMBE, 30, 2)

-- Pist boyunca ışık direkleri
for i = 0, 5 do
	for _, x in { -14, 14 } do
		local z = -24 - i * 16
		parca("Direk", Vector3.new(1, 18, 1), CFrame.new(x, 9, z), Color3.fromRGB(30, 30, 40), Enum.Material.Metal)
		local lamba = parca("Lamba", Vector3.new(2, 1, 2), CFrame.new(x, 18.5, z), if i % 2 == 0 then MOR else PEMBE, Enum.Material.Neon)
		local s = Instance.new("SpotLight")
		s.Face = Enum.NormalId.Bottom
		s.Angle = 70
		s.Range = 30
		s.Brightness = 3
		s.Color = lamba.Color
		s.Parent = lamba
	end
end

-- Büyük tabela
local tabela = parca("Tabela", Vector3.new(60, 16, 1), CFrame.new(0, 18, 40), Color3.fromRGB(16, 16, 24), Enum.Material.SmoothPlastic)
do
	local g = Instance.new("SurfaceGui")
	g.Face = Enum.NormalId.Front
	g.SizingMode = Enum.SurfaceGuiSizingMode.PixelsPerStud
	g.PixelsPerStud = 30
	g.LightInfluence = 0
	g.Parent = tabela
	local liste = Instance.new("UIListLayout")
	liste.HorizontalAlignment = Enum.HorizontalAlignment.Center
	liste.VerticalAlignment = Enum.VerticalAlignment.Center
	liste.Parent = g
	local ust = Instance.new("TextLabel")
	ust.Size = UDim2.new(1, 0, 0.55, 0)
	ust.BackgroundTransparency = 1
	ust.Text = "DEDOKİSTAN"
	ust.TextColor3 = Color3.new(1, 1, 1)
	ust.Font = Enum.Font.GothamBlack
	ust.TextScaled = true
	ust.Parent = g
	local alt = Instance.new("TextLabel")
	alt.Size = UDim2.new(1, 0, 0.3, 0)
	alt.BackgroundTransparency = 1
	alt.Text = "DENEME ODASI · limitedlarını giy, gez, poz ver"
	alt.TextColor3 = CAMGOBEGI
	alt.Font = Enum.Font.GothamBold
	alt.TextScaled = true
	alt.Parent = g
end
local tabelaKenar = parca("TabelaKenar", Vector3.new(61, 17, 0.6), CFrame.new(0, 18, 40.6), MOR, Enum.Material.Neon)
isik(tabelaKenar, MOR, 40, 1.5)
parca("TabelaAyak", Vector3.new(2, 10, 2), CFrame.new(-24, 5, 40), Color3.fromRGB(30, 30, 40), Enum.Material.Metal)
parca("TabelaAyak", Vector3.new(2, 10, 2), CFrame.new(24, 5, 40), Color3.fromRGB(30, 30, 40), Enum.Material.Metal)

-- Poz kürsüleri (podyumun etrafında)
for i = 0, 5 do
	local a = math.rad(i * 60 + 30)
	local konum = Vector3.new(math.cos(a) * 40, 0, math.sin(a) * 40)
	if konum.Z < -10 and math.abs(konum.X) < 20 then
		continue -- pistin önünü boş bırak
	end
	local renk = ({ MOR, CAMGOBEGI, PEMBE })[i % 3 + 1]
	silindir("Kursu", 10, 3, konum + Vector3.new(0, 1.5, 0), Color3.fromRGB(40, 40, 56), Enum.Material.Marble)
	local h = silindir("KursuHalka", 10.6, 0.3, konum + Vector3.new(0, 3.05, 0), renk, Enum.Material.Neon)
	isik(h, renk, 16, 1.5)
end

-- Küçük parkur (sağ tarafta): zıplayarak yükselen platformlar
local basla = Vector3.new(60, 0, 0)
for i = 0, 11 do
	local a = i * 0.65
	local k = basla + Vector3.new(math.cos(a) * 18, 2 + i * 2.6, math.sin(a) * 18)
	local renk = Color3.fromHSV((i / 12 + 0.7) % 1, 0.6, 1)
	local p = parca("Parkur", Vector3.new(6, 1, 6), CFrame.new(k), renk, Enum.Material.Neon)
	p.Transparency = 0.15
end
local tepe = silindir("ParkurTepe", 14, 1, basla + Vector3.new(0, 34, 0), Color3.fromRGB(255, 214, 90), Enum.Material.Neon)
isik(tepe, Color3.fromRGB(255, 214, 90), 40, 2)
parca("ParkurDirek", Vector3.new(3, 33, 3), CFrame.new(basla + Vector3.new(0, 16.5, 0)), Color3.fromRGB(30, 30, 40), Enum.Material.Metal)

-- Etrafı çevreleyen alçak duvar (düşmeyi engellemek için)
for _, d in { { 0, 160, 320, 1 }, { 0, -160, 320, 1 }, { 160, 0, 1, 320 }, { -160, 0, 1, 320 } } do
	local duvar = parca("Duvar", Vector3.new(d[3], 30, d[4]), CFrame.new(d[1], 15, d[2]), Color3.fromRGB(18, 18, 26), Enum.Material.SmoothPlastic)
	duvar.Transparency = 0.6
end

dunya.Parent = workspace

-- Podyum halkası yavaşça nefes alsın
TweenService:Create(halka, TweenInfo.new(2.4, Enum.EasingStyle.Sine, Enum.EasingDirection.InOut, -1, true), {
	Color = CAMGOBEGI,
}):Play()

-- Işıklandırma: akşam, sinematik
Lighting.ClockTime = 19.2
Lighting.Brightness = 2
Lighting.Ambient = Color3.fromRGB(40, 36, 60)
Lighting.OutdoorAmbient = Color3.fromRGB(70, 64, 100)
Lighting.EnvironmentDiffuseScale = 0.6
Lighting.EnvironmentSpecularScale = 0.8
local atmosfer = Instance.new("Atmosphere")
atmosfer.Density = 0.32
atmosfer.Color = Color3.fromRGB(120, 100, 200)
atmosfer.Decay = Color3.fromRGB(60, 40, 110)
atmosfer.Glare = 0.4
atmosfer.Haze = 1.6
atmosfer.Parent = Lighting
local parilti = Instance.new("BloomEffect")
parilti.Intensity = 0.8
parilti.Size = 28
parilti.Threshold = 1.6
parilti.Parent = Lighting
local renkDuz = Instance.new("ColorCorrectionEffect")
renkDuz.Contrast = 0.08
renkDuz.Saturation = 0.12
renkDuz.Parent = Lighting
