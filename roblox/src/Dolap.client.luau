--!strict
-- DEDOKİSTAN · Deneme Odası arayüzü (istemci)
-- Yalnızca gösterir ve istek yollar; neyin giyileceğine sunucu karar verir.

local Players = game:GetService("Players")
local ReplicatedStorage = game:GetService("ReplicatedStorage")
local TweenService = game:GetService("TweenService")

local oyuncu = Players.LocalPlayer
local klasor = ReplicatedStorage:WaitForChild("DenemeOdasi")
local istek = klasor:WaitForChild("Istek") :: RemoteEvent
local durum = klasor:WaitForChild("Durum") :: RemoteEvent

local MOR = Color3.fromRGB(124, 92, 255)
local KART = Color3.fromRGB(24, 24, 34)
local KART2 = Color3.fromRGB(36, 36, 50)
local SOLUK = Color3.fromRGB(170, 170, 190)

local TURLER: { [number]: string } = {
	[8] = "Hat", [41] = "Hair", [42] = "Face accessory", [43] = "Neck", [44] = "Shoulder",
	[45] = "Front", [46] = "Back", [47] = "Waist", [2] = "T-Shirt", [11] = "Shirt",
	[12] = "Pants", [17] = "Head", [18] = "Face",
}

local function kose(o: GuiObject, r: number)
	local c = Instance.new("UICorner")
	c.CornerRadius = UDim.new(0, r)
	c.Parent = o
end

local function bosluk(o: GuiObject, p: number)
	local u = Instance.new("UIPadding")
	u.PaddingLeft = UDim.new(0, p)
	u.PaddingRight = UDim.new(0, p)
	u.PaddingTop = UDim.new(0, p)
	u.PaddingBottom = UDim.new(0, p)
	u.Parent = o
end

local function etiket(metin: string, boyut: number, renk: Color3, kalin: boolean?): TextLabel
	local t = Instance.new("TextLabel")
	t.BackgroundTransparency = 1
	t.Text = metin
	t.TextSize = boyut
	t.TextColor3 = renk
	t.Font = if kalin then Enum.Font.GothamBold else Enum.Font.Gotham
	t.TextXAlignment = Enum.TextXAlignment.Left
	t.TextTruncate = Enum.TextTruncate.AtEnd
	return t
end

local function dugme(metin: string, renk: Color3): TextButton
	local b = Instance.new("TextButton")
	b.Text = metin
	b.TextSize = 14
	b.Font = Enum.Font.GothamBold
	b.TextColor3 = Color3.new(1, 1, 1)
	b.BackgroundColor3 = renk
	b.AutoButtonColor = true
	kose(b, 10)
	return b
end

local ekran = Instance.new("ScreenGui")
ekran.Name = "DenemeOdasi"
ekran.ResetOnSpawn = false
ekran.IgnoreGuiInset = false
ekran.ZIndexBehavior = Enum.ZIndexBehavior.Sibling

-- Aç/kapa düğmesi
local ac = dugme("👕 WARDROBE", MOR)
ac.Size = UDim2.fromOffset(128, 44)
ac.AnchorPoint = Vector2.new(0, 0.5)
ac.Position = UDim2.new(0, 12, 0.5, 28)
ac.Parent = ekran

-- Panel
local panel = Instance.new("Frame")
panel.Size = UDim2.new(0, 300, 0.72, 0)
panel.AnchorPoint = Vector2.new(0, 0.5)
panel.Position = UDim2.new(0, 152, 0.5, 0)
panel.BackgroundColor3 = KART
panel.BackgroundTransparency = 0.06
panel.Parent = ekran
kose(panel, 16)
bosluk(panel, 12)
local cerceve = Instance.new("UIStroke")
cerceve.Color = MOR
cerceve.Transparency = 0.5
cerceve.Thickness = 1.5
cerceve.Parent = panel
local olcu = Instance.new("UISizeConstraint")
olcu.MaxSize = Vector2.new(300, 380)
olcu.Parent = panel

local baslik = etiket("WARDROBE", 15, Color3.new(1, 1, 1), true)
baslik.Size = UDim2.new(1, 0, 0, 20)
baslik.Parent = panel
local alt = etiket("Limiteds you picked in the Dedokistan app", 12, SOLUK)
alt.Size = UDim2.new(1, 0, 0, 16)
alt.Position = UDim2.fromOffset(0, 22)
alt.Parent = panel

local liste = Instance.new("ScrollingFrame")
liste.Size = UDim2.new(1, 0, 1, -150)
liste.Position = UDim2.fromOffset(0, 46)
liste.BackgroundTransparency = 1
liste.BorderSizePixel = 0
liste.ScrollBarThickness = 4
liste.AutomaticCanvasSize = Enum.AutomaticSize.Y
liste.CanvasSize = UDim2.new()
liste.Parent = panel
local duzen = Instance.new("UIListLayout")
duzen.Padding = UDim.new(0, 6)
duzen.SortOrder = Enum.SortOrder.LayoutOrder
duzen.Parent = liste

local bos = etiket("You are not wearing anything yet.\nPick limiteds in the Dedokistan app, or type an item ID below.", 12, SOLUK)
bos.TextWrapped = true
bos.TextTruncate = Enum.TextTruncate.None
bos.Size = UDim2.new(1, 0, 0, 60)
bos.TextYAlignment = Enum.TextYAlignment.Top

-- ID ile ekle
local kutu = Instance.new("TextBox")
kutu.Size = UDim2.new(1, -84, 0, 38)
kutu.Position = UDim2.new(0, 0, 1, -94)
kutu.BackgroundColor3 = KART2
kutu.PlaceholderText = "Item ID"
kutu.PlaceholderColor3 = SOLUK
kutu.Text = ""
kutu.TextColor3 = Color3.new(1, 1, 1)
kutu.TextSize = 14
kutu.Font = Enum.Font.Gotham
kutu.ClearTextOnFocus = false
kutu.Parent = panel
kose(kutu, 10)
bosluk(kutu, 8)
local ekle = dugme("Wear", MOR)
ekle.Size = UDim2.fromOffset(76, 38)
ekle.Position = UDim2.new(1, -76, 1, -94)
ekle.Parent = panel

local sifirla = dugme("Reset to my avatar", KART2)
sifirla.Size = UDim2.new(1, 0, 0, 38)
sifirla.Position = UDim2.new(0, 0, 1, -48)
sifirla.Parent = panel

-- Bildirim
local bildirim = etiket("", 14, Color3.new(1, 1, 1), true)
bildirim.TextXAlignment = Enum.TextXAlignment.Center
bildirim.BackgroundColor3 = MOR
bildirim.BackgroundTransparency = 0
bildirim.Size = UDim2.fromOffset(320, 40)
bildirim.AnchorPoint = Vector2.new(0.5, 0)
bildirim.Position = UDim2.new(0.5, 0, 0, -60)
bildirim.Parent = ekran
kose(bildirim, 12)
local bildirimSira = 0

local function goster(mesaj: string)
	bildirimSira += 1
	local benim = bildirimSira
	bildirim.Text = mesaj
	TweenService:Create(bildirim, TweenInfo.new(0.35, Enum.EasingStyle.Back), { Position = UDim2.new(0.5, 0, 0, 16) }):Play()
	task.delay(2.6, function()
		if benim == bildirimSira then
			TweenService:Create(bildirim, TweenInfo.new(0.3), { Position = UDim2.new(0.5, 0, 0, -60) }):Play()
		end
	end)
end

local acik = false
local ilkAcildi = false
local function ayarla(yeni: boolean)
	acik = yeni
	panel.Visible = acik
	ac.Text = if acik then "✕ CLOSE" else "👕 WARDROBE"
end
ac.Activated:Connect(function()
	ayarla(not acik)
end)

local function satir(e: { id: number, ad: string, tur: number }, sira: number)
	local s = Instance.new("Frame")
	s.Size = UDim2.new(1, -6, 0, 54)
	s.BackgroundColor3 = KART2
	s.LayoutOrder = sira
	kose(s, 10)
	local resim = Instance.new("ImageLabel")
	resim.Size = UDim2.fromOffset(46, 46)
	resim.Position = UDim2.fromOffset(4, 4)
	resim.BackgroundColor3 = Color3.fromRGB(240, 240, 248)
	resim.Image = string.format("rbxthumb://type=Asset&id=%d&w=150&h=150", e.id)
	resim.Parent = s
	kose(resim, 8)
	local ad = etiket(e.ad, 13, Color3.new(1, 1, 1), true)
	ad.Size = UDim2.new(1, -100, 0, 18)
	ad.Position = UDim2.fromOffset(58, 9)
	ad.Parent = s
	local tur = etiket(TURLER[e.tur] or "Item", 12, SOLUK)
	tur.Size = UDim2.new(1, -100, 0, 16)
	tur.Position = UDim2.fromOffset(58, 28)
	tur.Parent = s
	local cikar = dugme("✕", Color3.fromRGB(70, 40, 60))
	cikar.Size = UDim2.fromOffset(34, 34)
	cikar.Position = UDim2.new(1, -40, 0, 10)
	cikar.Parent = s
	cikar.Activated:Connect(function()
		istek:FireServer("kaldir", e.id)
	end)
	s.Parent = liste
end

durum.OnClientEvent:Connect(function(esyalar: unknown, mesaj: unknown)
	for _, c in liste:GetChildren() do
		if c:IsA("GuiObject") then
			c.Parent = nil
		end
	end
	if typeof(esyalar) == "table" then
		local n = 0
		for i, e in esyalar :: { any } do
			if typeof(e) == "table" and typeof(e.id) == "number" and typeof(e.ad) == "string" and typeof(e.tur) == "number" then
				n += 1
				satir(e, i)
			end
		end
		if n == 0 then
			bos.Parent = liste
		elseif not ilkAcildi then
			ilkAcildi = true
			ayarla(true)
		end
		alt.Text = if n > 0 then n .. " items on · go climb!" else "Your own avatar"
	end
	if typeof(mesaj) == "string" and mesaj ~= "" then
		goster(mesaj)
	end
end)

local function giy()
	local metin = string.gsub(kutu.Text, "%D", "")
	if metin ~= "" then
		istek:FireServer("ekle", metin)
		kutu.Text = ""
	end
end
ekle.Activated:Connect(giy)
kutu.FocusLost:Connect(function(enter)
	if enter then
		giy()
	end
end)
sifirla.Activated:Connect(function()
	istek:FireServer("sifirla")
end)

bos.Parent = liste
ayarla(false)
ekran.Parent = oyuncu:WaitForChild("PlayerGui")
istek:FireServer("hazir")
