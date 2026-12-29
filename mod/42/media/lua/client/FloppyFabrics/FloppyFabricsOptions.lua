--[[
Floppy Fabrics: mod options (Build 42 PZAPI.ModOptions, Options > Mods). DECISIONS D89, D110.

- Enable: master switch (FloppyFabrics_setEnabled). Off = every cloth is drawn as vanilla.
- Wind: a band on the game's wind, in wind power units (0..1, x120 km/h) like Wind Sway's. The climate wind is raised to
  the minimum and capped at the maximum; direction stays the game's. Vanilla = no change. Custom = the two sliders.
- Quality: one preset sets simulation detail, the number of cloths simulated at once, the coarse-LOD distance and the
  distance beyond which cloths are drawn still. Custom = the three sliders.
- Fabrics: one switch per kind of fabric (D123). Off = that kind is drawn as vanilla, the rest keeps moving.
- Feature switches: interactions, curtain light; fabric sound volume (D111, 0 = off).

Combo indices are what ModOptions.ini stores: never reorder the items, append only.
The Java side clamps every value. Vanilla reads ModOptions.ini only when the options screen opens
(MainOptions:addModOptionsPanel), so the saved values are loaded and applied at game start as well; options:apply() runs
after Accept has stored the new values.
]]

if not PZAPI or not PZAPI.ModOptions then return end

local FloppyFabricsOptions = {}
local warned = {}

-- The Java globals are absent when the mod is enabled only in a save (ZombieBuddy exposes them only for mods on the
-- main-menu list) or the jar was not loaded. Nothing to print then: the Java side reads ModOptions.ini itself (D116).
local function call(name, ...)
    local fn = _G[name]
    if not fn then return end
    local ok, err = pcall(fn, ...)
    if not ok and not warned[name] then
        warned[name] = true
        print("[FloppyFabrics] " .. name .. " failed: " .. tostring(err))
    end
end

-- { min, max } in wind power (0..1). Index order = combo items.
local windPresets = {
    { 0.0, 1.0 },   -- Vanilla
    { 0.0, 0.25 },  -- Calm: never more than a fresh breeze (30 km/h)
    { 0.1, 1.0 },   -- Breezy: always at least a light breeze (12 km/h)
    { 0.25, 1.0 },  -- Windy: always at least a fresh breeze (30 km/h)
}

-- detail (x shipped resolution), cloths simulated at once, coarse-LOD distance (tiles), simulation distance (tiles)
local qualityPresets = {
    { detail = 0.5,  cap = 16,  lod = 6,  sim = 25 }, -- Low
    { detail = 0.75, cap = 32,  lod = 9,  sim = 35 }, -- Medium
    { detail = 1,    cap = 64,  lod = 12, sim = 45 }, -- High (shipped defaults)
    { detail = 2,    cap = 128, lod = 20, sim = 60 }, -- Ultra
}

local options = PZAPI.ModOptions:create("FloppyFabrics", "UI_FloppyFabrics_Options")

if not FloppyFabrics_setEnabled then
    options:addDescription("UI_FloppyFabrics_JavaMissing")
end

FloppyFabricsOptions.enable = options:addTickBox("enable", "UI_FloppyFabrics_Enable", true, "UI_FloppyFabrics_Enable_Tooltip")

options:addTitle("UI_FloppyFabrics_WindTitle")
FloppyFabricsOptions.wind = options:addComboBox("windPreset", "UI_FloppyFabrics_Wind", "UI_FloppyFabrics_Wind_Tooltip")
FloppyFabricsOptions.wind:addItem("UI_FloppyFabrics_Wind_Vanilla", true)
FloppyFabricsOptions.wind:addItem("UI_FloppyFabrics_Wind_Calm")
FloppyFabricsOptions.wind:addItem("UI_FloppyFabrics_Wind_Breezy")
FloppyFabricsOptions.wind:addItem("UI_FloppyFabrics_Wind_Windy")
FloppyFabricsOptions.wind:addItem("UI_FloppyFabrics_Wind_Custom")
FloppyFabricsOptions.windMin = options:addSlider("windMin", "UI_FloppyFabrics_WindMin", 0, 1, 0.05, 0, "UI_FloppyFabrics_WindMin_Tooltip")
FloppyFabricsOptions.windMax = options:addSlider("windMax", "UI_FloppyFabrics_WindMax", 0, 1, 0.05, 1, "UI_FloppyFabrics_WindMax_Tooltip")

options:addTitle("UI_FloppyFabrics_QualityTitle")
options:addDescription("UI_FloppyFabrics_Quality_Description")
FloppyFabricsOptions.quality = options:addComboBox("qualityPreset", "UI_FloppyFabrics_Quality", "UI_FloppyFabrics_Quality_Tooltip")
FloppyFabricsOptions.quality:addItem("UI_FloppyFabrics_Quality_Low")
FloppyFabricsOptions.quality:addItem("UI_FloppyFabrics_Quality_Medium")
FloppyFabricsOptions.quality:addItem("UI_FloppyFabrics_Quality_High", true)
FloppyFabricsOptions.quality:addItem("UI_FloppyFabrics_Quality_Ultra")
FloppyFabricsOptions.quality:addItem("UI_FloppyFabrics_Quality_Custom")
-- id "detail" is the 0.6/0.7 slider, so a value saved by those versions is kept for Custom
FloppyFabricsOptions.detail = options:addSlider("detail", "UI_FloppyFabrics_Detail", 0.5, 4, 0.25, 1, "UI_FloppyFabrics_Detail_Tooltip")
FloppyFabricsOptions.maxActive = options:addSlider("maxActive", "UI_FloppyFabrics_MaxActive", 8, 256, 8, 64, "UI_FloppyFabrics_MaxActive_Tooltip")
FloppyFabricsOptions.simDistance = options:addSlider("simDistance", "UI_FloppyFabrics_SimDistance", 15, 100, 5, 45, "UI_FloppyFabrics_SimDistance_Tooltip")

options:addTitle("UI_FloppyFabrics_FabricsTitle")
options:addDescription("UI_FloppyFabrics_Fabrics_Description")
-- { category (Category.java), option id, label [, tooltip] }. In 0.8 and 0.9 "decorations" was bunting and string lights,
-- "canopies" awnings and tents; the ids stay with bunting and awnings. Keep in step with SavedOptions.optionIds.
local fabrics = {
    { "flags", "flags", "UI_FloppyFabrics_Flags" },
    { "curtains", "curtains", "UI_FloppyFabrics_Curtains", "UI_FloppyFabrics_Curtains_Tooltip" },
    { "hangings", "hangings", "UI_FloppyFabrics_Hangings", "UI_FloppyFabrics_Hangings_Tooltip" },
    { "awnings", "canopies", "UI_FloppyFabrics_Canopies" },
    { "tents", "tents", "UI_FloppyFabrics_Tents" },
    { "bunting", "decorations", "UI_FloppyFabrics_Decorations" },
    { "lights", "stringLights", "UI_FloppyFabrics_StringLights" },
    { "nets", "nets", "UI_FloppyFabrics_Nets" },
}
for _, f in ipairs(fabrics) do
    FloppyFabricsOptions[f[2]] = options:addTickBox(f[2], f[3], true, f[4])
end

-- New switch -> the older one it was split from: until the player saves the new one, it starts at the old one's saved
-- value, so string lights and tents switched off in 0.9 stay off. Lines as PZAPI.ModOptions:save writes them.
local function inheritSaved()
    local reader = getFileReader("ModOptions.ini", false)
    if not reader then return end
    local saved = {}
    local line = reader:readLine()
    while line do
        local id, value = string.match(line, "^tickbox|FloppyFabrics|(%w+)|(%a+)%s*$")
        if id then saved[id] = value end
        line = reader:readLine()
    end
    reader:close()
    for new, old in pairs({ stringLights = "decorations", tents = "canopies" }) do
        if saved[new] == nil and saved[old] == "false" then FloppyFabricsOptions[new]:setValue(false) end
    end
end
inheritSaved()

options:addTitle("UI_FloppyFabrics_FeaturesTitle")
FloppyFabricsOptions.interactions = options:addTickBox("interactions", "UI_FloppyFabrics_Interactions", true, "UI_FloppyFabrics_Interactions_Tooltip")
FloppyFabricsOptions.curtainLight = options:addTickBox("curtainLight", "UI_FloppyFabrics_CurtainLight", true, "UI_FloppyFabrics_CurtainLight_Tooltip")
FloppyFabricsOptions.soundVolume = options:addSlider("soundVolume", "UI_FloppyFabrics_SoundVolume", 0, 1, 0.05, 0.4, "UI_FloppyFabrics_SoundVolume_Tooltip")

function FloppyFabricsOptions.applyWind()
    local band = windPresets[FloppyFabricsOptions.wind:getValue()]
    local lo = band and band[1] or FloppyFabricsOptions.windMin:getValue()
    local hi = band and band[2] or FloppyFabricsOptions.windMax:getValue()
    call("FloppyFabrics_windBand", lo, hi)
end

function FloppyFabricsOptions.applyQuality()
    local q = qualityPresets[FloppyFabricsOptions.quality:getValue()]
    if not q then
        local sim = FloppyFabricsOptions.simDistance:getValue()
        -- coarse LOD at the same share of the simulation distance as the shipped 12 of 45 tiles
        q = { detail = FloppyFabricsOptions.detail:getValue(), cap = FloppyFabricsOptions.maxActive:getValue(),
              lod = sim * 12 / 45, sim = sim }
    end
    call("FloppyFabrics_setDetail", q.detail)
    call("FloppyFabrics_setCap", q.cap)
    call("FloppyFabrics_lodDistance", q.lod)
    call("FloppyFabrics_simDistance", q.sim)
end

function FloppyFabricsOptions.applyAll()
    call("FloppyFabrics_setEnabled", FloppyFabricsOptions.enable:getValue())
    FloppyFabricsOptions.applyWind()
    FloppyFabricsOptions.applyQuality()
    call("FloppyFabrics_interactions", FloppyFabricsOptions.interactions:getValue())
    call("FloppyFabrics_curtainLight", FloppyFabricsOptions.curtainLight:getValue())
    for _, f in ipairs(fabrics) do
        call("FloppyFabrics_category", f[1], FloppyFabricsOptions[f[2]]:getValue())
    end
    call("FloppyFabrics_soundVolume", FloppyFabricsOptions.soundVolume:getValue())
end

-- kept for callers of 0.7
FloppyFabricsOptions.applyDetail = FloppyFabricsOptions.applyQuality

function options:apply()
    FloppyFabricsOptions.applyAll()
end

local function onGameStart()
    PZAPI.ModOptions:load()
    FloppyFabricsOptions.applyAll()
end

Events.OnGameStart.Add(onGameStart)

return FloppyFabricsOptions
