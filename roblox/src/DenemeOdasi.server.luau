--!strict
-- DEDOKİSTAN · Deneme Odası (sunucu)
-- Uygulamadan gelen limitedları oyuncunun GERÇEK avatarına giydirir.
-- Uygulama şu linki açar: https://www.roblox.com/games/start?placeId=<yer>&launchData=<id,id,...>
-- Tüm kararlar sunucuda: istemciden gelen her şey doğrulanır, eşyalar Roblox kataloğundan kontrol edilir.

local Players = game:GetService("Players")
local MarketplaceService = game:GetService("MarketplaceService")
local ReplicatedStorage = game:GetService("ReplicatedStorage")

local EN_FAZLA = 12

-- Roblox AssetTypeId -> HumanoidDescription alanı
local AKSESUAR: { [number]: string } = {
	[8] = "HatAccessory",
	[41] = "HairAccessory",
	[42] = "FaceAccessory",
	[43] = "NeckAccessory",
	[44] = "ShouldersAccessory",
	[45] = "FrontAccessory",
	[46] = "BackAccessory",
	[47] = "WaistAccessory",
}
local TEKLI: { [number]: string } = {
	[2] = "GraphicTShirt",
	[11] = "Shirt",
	[12] = "Pants",
	[17] = "Head",
	[18] = "Face",
}

type Esya = { id: number, ad: string, tur: number }
type Durum = {
	esyalar: { Esya },
	temel: HumanoidDescription?,
	mesgul: boolean,
	tekrar: boolean,
}

local durumlar: { [Player]: Durum } = {}
local urunOnbellek: { [number]: Esya | false } = {}

-- Uzak olaylar: yalnızca sunucu oluşturur
local klasor = Instance.new("Folder")
klasor.Name = "DenemeOdasi"
local istek = Instance.new("RemoteEvent")
istek.Name = "Istek"
istek.Parent = klasor
local bildir = Instance.new("RemoteEvent")
bildir.Name = "Durum"
bildir.Parent = klasor
klasor.Parent = ReplicatedStorage

-- Oyuncu başına basit jeton kovası
local kovalar: { [Player]: { jeton: number, son: number } } = {}
local function izin(oyuncu: Player): boolean
	local simdi = os.clock()
	local k = kovalar[oyuncu]
	if not k then
		k = { jeton = 5, son = simdi }
		kovalar[oyuncu] = k
	end
	k.jeton = math.min(5, k.jeton + (simdi - k.son) * 1.5)
	k.son = simdi
	if k.jeton < 1 then
		return false
	end
	k.jeton -= 1
	return true
end

local function idCoz(x: unknown): number?
	local n: number?
	if typeof(x) == "number" then
		n = x
	elseif typeof(x) == "string" and #x <= 16 and string.match(x, "^%d+$") then
		n = tonumber(x)
	end
	if n == nil or n ~= n or n ~= math.floor(n) or n < 1 or n > 9e15 then
		return nil
	end
	return n
end

-- Eşyayı katalogdan doğrula (ad + tür); desteklenmeyen tür ise false
local function urun(id: number): Esya?
	local o = urunOnbellek[id]
	if o ~= nil then
		return if o then o else nil
	end
	local ok, bilgi = pcall(function()
		return MarketplaceService:GetProductInfo(id, Enum.InfoType.Asset)
	end)
	if not ok or typeof(bilgi) ~= "table" then
		return nil -- geçici hata: önbelleğe alma
	end
	local tur = (bilgi :: any).AssetTypeId
	if typeof(tur) ~= "number" or (AKSESUAR[tur] == nil and TEKLI[tur] == nil) then
		urunOnbellek[id] = false
		return nil
	end
	local ad = (bilgi :: any).Name
	local e: Esya = { id = id, ad = if typeof(ad) == "string" then string.sub(ad, 1, 60) else tostring(id), tur = tur }
	urunOnbellek[id] = e
	return e
end

local function gonder(oyuncu: Player, mesaj: string?)
	local d = durumlar[oyuncu]
	if not d then
		return
	end
	local liste = {}
	for _, e in d.esyalar do
		table.insert(liste, { id = e.id, ad = e.ad, tur = e.tur })
	end
	bildir:FireClient(oyuncu, liste, mesaj)
end

local function temelAciklama(oyuncu: Player, d: Durum): HumanoidDescription?
	if d.temel then
		return d.temel
	end
	local ok, desc = pcall(function()
		return Players:GetHumanoidDescriptionFromUserId(math.max(1, oyuncu.UserId))
	end)
	if ok and desc then
		d.temel = desc
		return desc
	end
	local karakter = oyuncu.Character
	local hum = karakter and karakter:FindFirstChildOfClass("Humanoid")
	if hum then
		local ok2, uygulanan = pcall(function()
			return hum:GetAppliedDescription()
		end)
		if ok2 and uygulanan then
			d.temel = uygulanan
			return uygulanan
		end
	end
	return nil
end

local function giydir(oyuncu: Player)
	local d = durumlar[oyuncu]
	if not d then
		return
	end
	if d.mesgul then
		d.tekrar = true
		return
	end
	d.mesgul = true
	repeat
		d.tekrar = false
		local karakter = oyuncu.Character
		local hum = karakter and karakter:FindFirstChildOfClass("Humanoid")
		local temel = temelAciklama(oyuncu, d)
		if hum and temel and hum.Health > 0 then
			local yeni = temel:Clone()
			for _, e in d.esyalar do
				local alan = AKSESUAR[e.tur]
				if alan then
					local mevcut = (yeni :: any)[alan] :: string
					local s = tostring(e.id)
					local var = false
					for parca in string.gmatch(mevcut, "[^,%s]+") do
						if parca == s then
							var = true
						end
					end
					if not var then
						(yeni :: any)[alan] = if mevcut == "" then s else mevcut .. "," .. s
					end
				else
					local tek = TEKLI[e.tur]
					if tek then
						(yeni :: any)[tek] = e.id
					end
				end
			end
			local ok, hata = pcall(function()
				hum:ApplyDescription(yeni)
			end)
			yeni:Destroy()
			if not ok then
				warn("[DenemeOdasi] giydirilemedi:", hata)
			end
		end
	until not d.tekrar or durumlar[oyuncu] == nil
	d.mesgul = false
end

local function ekle(oyuncu: Player, id: number): string?
	local d = durumlar[oyuncu]
	if not d then
		return nil
	end
	for _, e in d.esyalar do
		if e.id == id then
			return "You are already wearing this."
		end
	end
	if #d.esyalar >= EN_FAZLA then
		return "You can wear up to " .. EN_FAZLA .. " items."
	end
	local e = urun(id)
	if not e then
		return "This item cannot be worn (must be an accessory, clothing, face or head)."
	end
	-- Aynı tekil türden (gömlek, yüz...) yalnızca bir tane olur
	if TEKLI[e.tur] then
		for i = #d.esyalar, 1, -1 do
			if d.esyalar[i].tur == e.tur then
				table.remove(d.esyalar, i)
			end
		end
	end
	table.insert(d.esyalar, e)
	return nil
end

local function kur(oyuncu: Player)
	local d: Durum = { esyalar = {}, temel = nil, mesgul = false, tekrar = false }
	durumlar[oyuncu] = d

	oyuncu.CharacterAppearanceLoaded:Connect(function()
		task.defer(giydir, oyuncu)
	end)
	-- characters built by script (R6) never fire CharacterAppearanceLoaded
	oyuncu.CharacterAdded:Connect(function()
		task.wait(0.8)
		if #d.esyalar > 0 then
			giydir(oyuncu)
		end
	end)

	-- Uygulamadan gelen liste: "123,456,789"
	local ok, katilim = pcall(function()
		return oyuncu:GetJoinData()
	end)
	local veri = if ok and typeof(katilim) == "table" then (katilim :: any).LaunchData else nil
	if typeof(veri) == "string" and #veri <= 400 then
		local sayi = 0
		for parca in string.gmatch(veri, "[^,%s]+") do
			sayi += 1
			if sayi > EN_FAZLA * 2 then
				break
			end
			local id = idCoz(parca)
			if id then
				ekle(oyuncu, id)
			end
		end
	end
	gonder(oyuncu, if #d.esyalar > 0 then "Your limiteds are on. Good luck climbing!" else nil)
	if oyuncu:HasAppearanceLoaded() then
		giydir(oyuncu)
	end
end
Players.PlayerAdded:Connect(kur)

Players.PlayerRemoving:Connect(function(oyuncu)
	local d = durumlar[oyuncu]
	if d and d.temel then
		d.temel:Destroy()
	end
	durumlar[oyuncu] = nil
	kovalar[oyuncu] = nil
end)

-- İstemci istekleri: ("hazir") | ("ekle", id) | ("kaldir", id) | ("sifirla")
istek.OnServerEvent:Connect(function(oyuncu: Player, islem: unknown, deger: unknown)
	if typeof(islem) ~= "string" then
		return
	end
	if not izin(oyuncu) then
		return
	end
	local d = durumlar[oyuncu]
	if not d then
		return
	end
	if islem == "hazir" then
		gonder(oyuncu, nil)
	elseif islem == "ekle" then
		local id = idCoz(deger)
		if not id then
			gonder(oyuncu, "Enter a valid item ID.")
			return
		end
		local hata = ekle(oyuncu, id)
		gonder(oyuncu, hata or "Equipped!")
		if not hata then
			giydir(oyuncu)
		end
	elseif islem == "kaldir" then
		local id = idCoz(deger)
		if not id then
			return
		end
		for i, e in d.esyalar do
			if e.id == id then
				table.remove(d.esyalar, i)
				gonder(oyuncu, "Removed.")
				giydir(oyuncu)
				return
			end
		end
	elseif islem == "sifirla" then
		table.clear(d.esyalar)
		gonder(oyuncu, "Back to your own avatar.")
		giydir(oyuncu)
	end
end)

-- Studio'da betik oyuncudan sonra başlarsa
for _, oyuncu in Players:GetPlayers() do
	if not durumlar[oyuncu] then
		task.spawn(kur, oyuncu)
	end
end
