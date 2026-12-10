--!strict
-- DEDOKİSTAN KULESİ (istemci): süre, kat göstergesi, duyurular ve zıplatıcılar.
-- İstemci yalnızca gösterir; ölüm, bitiş ve kazanma sunucuda denetlenir.

local Players = game:GetService("Players")
local RunService = game:GetService("RunService")
local TweenService = game:GetService("TweenService")
local ReplicatedStorage = game:GetService("ReplicatedStorage")

local oyuncu = Players.LocalPlayer
local kule = ReplicatedStorage:WaitForChild("Kule") :: Folder
local duyuru = kule:WaitForChild("Duyuru") :: RemoteEvent

local KART = Color3.fromRGB(19, 19, 26)
local ALTIN = Color3.fromRGB(255, 214, 90)

local function kose(o: GuiObject, r: number)
	local c = Instance.new("UICorner")
	c.CornerRadius = UDim.new(0, r)
	c.Parent = o
end

local function yazi(ebeveyn: Instance, boyut: number, renk: Color3, kalin: boolean): TextLabel
	local t = Instance.new("TextLabel")
	t.BackgroundTransparency = 1
	t.TextSize = boyut
	t.TextColor3 = renk
	t.Font = if kalin then Enum.Font.GothamBlack else Enum.Font.GothamMedium
	t.Size = UDim2.new(1, 0, 0, boyut + 4)
	t.Text = ""
	t.Parent = ebeveyn
	return t
end

local ekran = Instance.new("ScreenGui")
ekran.Name = "KuleHUD"
ekran.ResetOnSpawn = false
ekran.ZIndexBehavior = Enum.ZIndexBehavior.Sibling

-- Üstte: süre + kat
local ust = Instance.new("Frame")
ust.AnchorPoint = Vector2.new(0.5, 0)
ust.Position = UDim2.new(0.5, 0, 0, 8)
ust.Size = UDim2.fromOffset(230, 70)
ust.BackgroundColor3 = KART
ust.BackgroundTransparency = 0.15
ust.Parent = ekran
kose(ust, 16)
local liste = Instance.new("UIListLayout")
liste.HorizontalAlignment = Enum.HorizontalAlignment.Center
liste.VerticalAlignment = Enum.VerticalAlignment.Center
liste.Parent = ust
local sure = yazi(ust, 26, Color3.new(1, 1, 1), true)
local katYazi = yazi(ust, 13, Color3.fromRGB(180, 180, 200), false)
local cubukArka = Instance.new("Frame")
cubukArka.Size = UDim2.new(0.8, 0, 0, 5)
cubukArka.BackgroundColor3 = Color3.fromRGB(45, 45, 60)
cubukArka.Parent = ust
kose(cubukArka, 3)
local cubuk = Instance.new("Frame")
cubuk.Size = UDim2.fromScale(0, 1)
cubuk.BackgroundColor3 = ALTIN
cubuk.Parent = cubukArka
kose(cubuk, 3)

-- Ortada: duyuru
local mesaj = Instance.new("TextLabel")
mesaj.AnchorPoint = Vector2.new(0.5, 0)
mesaj.Position = UDim2.new(0.5, 0, 0, 90)
mesaj.Size = UDim2.fromOffset(420, 44)
mesaj.BackgroundColor3 = KART
mesaj.BackgroundTransparency = 0.1
mesaj.TextColor3 = ALTIN
mesaj.Font = Enum.Font.GothamBold
mesaj.TextSize = 18
mesaj.TextWrapped = true
mesaj.Visible = false
mesaj.Parent = ekran
kose(mesaj, 12)

local mesajNo = 0
local function goster(metin: string, sn: number)
	mesajNo += 1
	local bu = mesajNo
	mesaj.Text = metin
	mesaj.Visible = true
	mesaj.TextTransparency = 0
	task.delay(sn, function()
		if bu == mesajNo then
			mesaj.Visible = false
		end
	end)
end

ekran.Parent = oyuncu:WaitForChild("PlayerGui")

local function sureYaz(sn: number): string
	sn = math.max(0, math.floor(sn))
	return string.format("%d:%02d", sn // 60, sn % 60)
end

duyuru.OnClientEvent:Connect(function(tur: unknown, ad: unknown, sn: unknown)
	if tur == "bitti" and typeof(ad) == "string" and typeof(sn) == "number" then
		if ad == oyuncu.DisplayName then
			goster("🏆 Kuleyi bitirdin! Süre: " .. sureYaz(sn), 6)
		else
			goster("🏆 " .. ad .. " kuleyi bitirdi (" .. sureYaz(sn) .. ")", 5)
		end
	elseif tur == "yeni" then
		goster("🔀 Süre bitti! Kule yeniden karıldı, baştan tırman.", 5)
	end
end)

-- Zıplatıcılar: yalnızca kendi karakterini iter (karakter fiziği zaten istemcide)
local sonZiplama = 0
local isin = RaycastParams.new()
isin.FilterType = Enum.RaycastFilterType.Exclude

local sonGuncelleme = 0
RunService.Heartbeat:Connect(function()
	local simdi = os.clock()
	local karakter = oyuncu.Character
	local kok = karakter and karakter:FindFirstChild("HumanoidRootPart")

	if kok and kok:IsA("BasePart") and karakter and simdi - sonZiplama > 0.4 then
		isin.FilterDescendantsInstances = { karakter }
		local sonuc = workspace:Raycast(kok.Position, Vector3.new(0, -3.6, 0), isin)
		local guc = sonuc and sonuc.Instance:GetAttribute("Ziplat")
		if typeof(guc) == "number" then
			sonZiplama = simdi
			local v = kok.AssemblyLinearVelocity
			kok.AssemblyLinearVelocity = Vector3.new(v.X, math.clamp(guc, 0, 90), v.Z)
		end
	end

	if simdi - sonGuncelleme < 0.2 then
		return
	end
	sonGuncelleme = simdi
	local bitis = kule:GetAttribute("Bitis")
	if typeof(bitis) == "number" then
		local kalan = bitis - workspace:GetServerTimeNow()
		sure.Text = "⏱ " .. sureYaz(kalan)
		sure.TextColor3 = if kalan < 30 then Color3.fromRGB(255, 90, 90) else Color3.new(1, 1, 1)
	end
	local katSayi = kule:GetAttribute("KatSayisi")
	local katBoy = kule:GetAttribute("KatYukseklik")
	local adlar = kule:GetAttribute("Katlar")
	if kok and kok:IsA("BasePart") and typeof(katSayi) == "number" and typeof(katBoy) == "number" then
		local oran = math.clamp(kok.Position.Y / (katSayi * katBoy), 0, 1)
		local kat = math.clamp(math.floor((kok.Position.Y - 1) / katBoy) + 1, 1, katSayi)
		local ad = ""
		if typeof(adlar) == "string" then
			ad = string.split(adlar, "|")[kat] or ""
		end
		katYazi.Text = string.format("Kat %d/%d · %s", kat, katSayi, ad)
		TweenService:Create(cubuk, TweenInfo.new(0.2), { Size = UDim2.fromScale(oran, 1) }):Play()
	end
end)
