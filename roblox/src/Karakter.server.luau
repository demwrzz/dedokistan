--!strict
-- Everyone plays as R6. We build each character ourselves from the player's own avatar
-- (HumanoidDescription) with the R6 rig, so this works regardless of the game's avatar setting.
-- If that ever fails, we fall back to a normal spawn so nobody gets stuck.

local Players = game:GetService("Players")

Players.CharacterAutoLoads = false

local SPAWN = Vector3.new(0, 3.6, 40)
local PROTECT = 4 -- seconds of spawn protection (ForceField)

local descCache: { [Player]: HumanoidDescription } = {}
local spawning: { [Player]: boolean } = {}

local function description(p: Player): HumanoidDescription
	local cached = descCache[p]
	if cached then
		return cached
	end
	for i = 1, 3 do
		local ok, d = pcall(function()
			return Players:GetHumanoidDescriptionFromUserId(math.max(1, p.UserId))
		end)
		if ok and d then
			descCache[p] = d
			return d
		end
		task.wait(i)
	end
	return Instance.new("HumanoidDescription")
end

local spawnCharacter: (Player) -> ()

local function hook(p: Player, ch: Model)
	if ch:GetAttribute("TowerHooked") then
		return
	end
	ch:SetAttribute("TowerHooked", true)
	local h = ch:WaitForChild("Humanoid", 10)
	if not h or not h:IsA("Humanoid") then
		return
	end
	local ff = Instance.new("ForceField")
	ff.Visible = true
	ff.Parent = ch
	task.delay(PROTECT, function()
		ff:Destroy()
	end)
	h.Died:Connect(function()
		task.wait(Players.RespawnTime)
		if p.Parent and p.Character == ch then
			spawnCharacter(p)
		end
	end)
end

spawnCharacter = function(p: Player)
	if spawning[p] or not p.Parent then
		return
	end
	spawning[p] = true
	local old = p.Character
	local pos = SPAWN + Vector3.new(math.random(-5, 5), 0, math.random(-5, 5))
	local desc = description(p)
	local ok, model = pcall(function()
		return Players:CreateHumanoidModelFromDescription(desc:Clone(), Enum.HumanoidRigType.R6)
	end)
	if ok and model and model:FindFirstChild("Animate") and model:FindFirstChild("HumanoidRootPart") then
		model.Name = p.Name
		model:PivotTo(CFrame.new(pos) * CFrame.Angles(0, math.pi, 0))
		p.Character = model
		model.Parent = workspace
		if old and old ~= model then
			old:Destroy()
		end
		hook(p, model)
	else
		warn("[Character] R6 build failed, using a normal spawn:", if ok then "missing parts" else model)
		p:LoadCharacter()
	end
	spawning[p] = nil
end

Players.PlayerAdded:Connect(function(p)
	-- normal spawns (fallback) also get spawn protection + respawning
	p.CharacterAdded:Connect(function(ch)
		task.defer(hook, p, ch)
	end)
	spawnCharacter(p)
end)
for _, p in Players:GetPlayers() do
	if not p.Character then
		task.spawn(spawnCharacter, p)
	end
end

Players.PlayerRemoving:Connect(function(p)
	local ch = p.Character
	if ch then
		ch:Destroy()
	end
	local d = descCache[p]
	if d then
		d:Destroy()
	end
	descCache[p] = nil
	spawning[p] = nil
end)
