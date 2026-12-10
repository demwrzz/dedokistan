--!strict
-- Shop (server): buying and equipping trails, auras and perks.
-- The client only REQUESTS; prices, balances and ownership are checked here.

local Players = game:GetService("Players")
local ReplicatedStorage = game:GetService("ReplicatedStorage")
local ServerScriptService = game:GetService("ServerScriptService")

local Katalog = require(ReplicatedStorage:WaitForChild("Katalog"))
local Veri = require(ServerScriptService:WaitForChild("Veri"))

local ag = Instance.new("Folder")
ag.Name = "Shop"
local istek = Instance.new("RemoteEvent")
istek.Name = "Request"
istek.Parent = ag
local sonuc = Instance.new("RemoteEvent")
sonuc.Name = "Result"
sonuc.Parent = ag
ag.Parent = ReplicatedStorage

-- simple token bucket per player
local kovalar: { [Player]: { t: number, son: number } } = {}
local function izin(p: Player): boolean
	local simdi = os.clock()
	local k = kovalar[p]
	if not k then
		k = { t = 6, son = simdi }
		kovalar[p] = k
	end
	k.t = math.min(6, k.t + (simdi - k.son) * 2)
	k.son = simdi
	if k.t < 1 then
		return false
	end
	k.t -= 1
	return true
end
Players.PlayerRemoving:Connect(function(p)
	kovalar[p] = nil
end)

-- ------------------------------------------------------------------ cosmetics on the character
local AURA: { [string]: { tex: string, rate: number, size: number, speed: NumberRange, life: NumberRange, light: number, acc: Vector3 } } = {
	aura_sparkle = { tex = "rbxasset://textures/particles/sparkles_main.dds", rate = 18, size = 0.6, speed = NumberRange.new(1, 3), life = NumberRange.new(0.6, 1.2), light = 1, acc = Vector3.new(0, 2, 0) },
	aura_snow = { tex = "rbxasset://textures/particles/sparkles_main.dds", rate = 30, size = 0.35, speed = NumberRange.new(0.5, 1.5), life = NumberRange.new(1.5, 2.5), light = 0.4, acc = Vector3.new(0, -4, 0) },
	aura_flame = { tex = "rbxasset://textures/particles/fire_main.dds", rate = 40, size = 1.6, speed = NumberRange.new(2, 4), life = NumberRange.new(0.4, 0.8), light = 1, acc = Vector3.new(0, 6, 0) },
	aura_void = { tex = "rbxasset://textures/particles/smoke_main.dds", rate = 25, size = 2.2, speed = NumberRange.new(0.5, 1.5), life = NumberRange.new(0.8, 1.4), light = 0.8, acc = Vector3.new(0, 1, 0) },
	aura_hearts = { tex = "rbxasset://textures/particles/sparkles_main.dds", rate = 10, size = 0.9, speed = NumberRange.new(1, 2), life = NumberRange.new(1, 1.6), light = 0.6, acc = Vector3.new(0, 3, 0) },
}

local function renkDizisi(renkler: { Color3 }): ColorSequence
	if #renkler == 1 then
		return ColorSequence.new(renkler[1])
	end
	local k = {}
	for i, r in renkler do
		table.insert(k, ColorSequenceKeypoint.new((i - 1) / (#renkler - 1), r))
	end
	return ColorSequence.new(k)
end

local function giydir(p: Player)
	local karakter = p.Character
	local kok = karakter and karakter:FindFirstChild("HumanoidRootPart")
	local h = karakter and karakter:FindFirstChildOfClass("Humanoid")
	if not kok or not kok:IsA("BasePart") or not h then
		return
	end
	local pr = Veri.al(p)
	if not pr then
		return
	end
	for _, c in kok:GetChildren() do
		if c:GetAttribute("TowerCosmetic") then
			c:Destroy()
		end
	end

	-- trail
	local iz = pr.trail and Katalog.byId[pr.trail]
	if iz then
		local a0 = Instance.new("Attachment")
		a0.Position = Vector3.new(0, 0.9, 0)
		a0:SetAttribute("TowerCosmetic", true)
		a0.Parent = kok
		local a1 = Instance.new("Attachment")
		a1.Position = Vector3.new(0, -0.9, 0)
		a1:SetAttribute("TowerCosmetic", true)
		a1.Parent = kok
		local t = Instance.new("Trail")
		t.Attachment0 = a0
		t.Attachment1 = a1
		t.Color = renkDizisi(iz.colors)
		t.Lifetime = 0.7
		t.MinLength = 0.05
		t.LightEmission = 0.8
		t.FaceCamera = true
		t.Transparency = NumberSequence.new({ NumberSequenceKeypoint.new(0, 0.1), NumberSequenceKeypoint.new(1, 1) })
		t.WidthScale = NumberSequence.new({ NumberSequenceKeypoint.new(0, 1), NumberSequenceKeypoint.new(1, 0.2) })
		t:SetAttribute("TowerCosmetic", true)
		t.Parent = kok
	end

	-- aura
	local au = pr.aura and Katalog.byId[pr.aura]
	local ayar = pr.aura and AURA[pr.aura]
	if au and ayar then
		local e = Instance.new("ParticleEmitter")
		e.Texture = ayar.tex
		e.Rate = ayar.rate
		e.Lifetime = ayar.life
		e.Speed = ayar.speed
		e.SpreadAngle = Vector2.new(180, 180)
		e.Acceleration = ayar.acc
		e.LightEmission = ayar.light
		e.Color = renkDizisi(au.colors)
		e.Size = NumberSequence.new({ NumberSequenceKeypoint.new(0, ayar.size), NumberSequenceKeypoint.new(1, 0) })
		e.Transparency = NumberSequence.new({ NumberSequenceKeypoint.new(0, 0.2), NumberSequenceKeypoint.new(1, 1) })
		e.RotSpeed = NumberRange.new(-90, 90)
		e:SetAttribute("TowerCosmetic", true)
		e.Parent = kok
		local l = Instance.new("PointLight")
		l.Color = au.colors[1]
		l.Range = 10
		l.Brightness = 1.2
		l:SetAttribute("TowerCosmetic", true)
		l.Parent = kok
	end

	-- perks
	h.WalkSpeed = if pr.perks.perk_speed then 20 else 16
	if h.UseJumpPower then
		h.JumpPower = if pr.perks.perk_jump then 58 else 50
	else
		h.JumpHeight = if pr.perks.perk_jump then 9.6 else 7.2
	end
end

local function kur(p: Player)
	p.CharacterAdded:Connect(function()
		task.wait(0.2)
		giydir(p)
	end)
	-- the try-on system may re-apply the avatar; put cosmetics back afterwards
	p.CharacterAppearanceLoaded:Connect(function()
		task.wait(0.5)
		giydir(p)
	end)
	p:GetAttributeChangedSignal("ProfileReady"):Connect(function()
		giydir(p)
	end)
end
Players.PlayerAdded:Connect(kur)
for _, p in Players:GetPlayers() do
	kur(p)
end

-- ------------------------------------------------------------------ requests
-- ("buy", id) | ("equip", id) | ("unequip", kind)
istek.OnServerEvent:Connect(function(p: Player, islem: unknown, deger: unknown)
	if typeof(islem) ~= "string" or typeof(deger) ~= "string" or #deger > 40 then
		return
	end
	if not izin(p) then
		return
	end
	local pr = Veri.al(p)
	if not pr then
		sonuc:FireClient(p, false, "Your data is still loading...")
		return
	end

	if islem == "daily" then
		local odul, seri = Veri.gunluk(p)
		if odul > 0 then
			sonuc:FireClient(p, true, "Day " .. seri .. " reward: +" .. odul .. " 🪙", "daily")
			task.spawn(Veri.kaydet, p)
		end
		return
	elseif islem == "quest" then
		local odul = Veri.gorevAl(p, deger)
		if odul > 0 then
			sonuc:FireClient(p, true, "Quest complete! +" .. odul .. " 🪙", "quest")
			task.spawn(Veri.kaydet, p)
		end
		return
	end

	if islem == "unequip" then
		Veri.degistir(p, function(x)
			if deger == "aura" then
				x.aura = nil
			end
		end)
		giydir(p)
		return
	end

	local it = Katalog.byId[deger]
	if not it then
		return
	end

	if islem == "buy" then
		if pr.owned[it.id] then
			sonuc:FireClient(p, false, "You already own " .. it.name .. ".")
			return
		end
		if not pr.yuklendi then
			sonuc:FireClient(p, false, "Your data could not load, so the shop is disabled to protect your coins. Rejoin!")
			return
		end
		if pr.coins < it.price then
			sonuc:FireClient(p, false, "Not enough coins! You need " .. (it.price - pr.coins) .. " more.")
			return
		end
		Veri.degistir(p, function(x)
			x.coins -= it.price
			x.owned[it.id] = true
			if it.kind == "trail" then
				x.trail = it.id
			elseif it.kind == "aura" then
				x.aura = it.id
			elseif it.kind == "weapon" then
				x.weapon = it.id
			else
				x.perks[it.id] = true
			end
		end)
		task.spawn(Veri.kaydet, p)
		giydir(p)
		sonuc:FireClient(p, true, "Purchased " .. it.icon .. " " .. it.name .. "!", it.id)
	elseif islem == "equip" then
		if not pr.owned[it.id] then
			return
		end
		Veri.degistir(p, function(x)
			if it.kind == "trail" then
				x.trail = it.id
			elseif it.kind == "aura" then
				x.aura = if x.aura == it.id then nil else it.id
			elseif it.kind == "weapon" then
				x.weapon = if x.weapon == it.id then nil else it.id
			else
				x.perks[it.id] = if x.perks[it.id] then nil else true
			end
		end)
		giydir(p)
	end
end)
