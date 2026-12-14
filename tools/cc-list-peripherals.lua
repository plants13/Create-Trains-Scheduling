-- cc-list-peripherals.lua
-- 列出 ComputerCraft 电脑当前连接的所有外设、类型与可用方法。
-- 如果连接了显示器（monitor），输出到显示器上（支持分页翻页）；否则输出到电脑终端。
--
-- 注意：CC 的终端/显示器使用同一种点阵字体，只有 ASCII 字形，所以屏幕上的文本全部用英文，
--       避免中文显示成空白或乱码（源码注释保留中文）。
--
-- 用法（在 CC 电脑上）：
--   listperipherals              列出全部外设
--   listperipherals create       只显示名字或类型包含 "create" 的外设
--
-- 安装：在电脑上执行 `edit tools/cc-list-peripherals.lua`，把本文件内容粘贴进去。

local args = { ... }
local filter = args[1]
if filter ~= nil then
    filter = string.lower(tostring(filter))
end

local function matches(text)
    if filter == nil then
        return true
    end
    if text == nil then
        return false
    end
    return string.find(string.lower(tostring(text)), filter, 1, true) ~= nil
end

-- 兼容不同 CC 版本：优先用 hasType，没有就退回 getType
local function isType(name, wanted)
    if peripheral.hasType ~= nil then
        local ok, has = pcall(peripheral.hasType, name, wanted)
        if ok then
            return has == true
        end
    end
    local ok, ptype = pcall(peripheral.getType, name)
    return ok and ptype == wanted
end

local function waitKey()
    while true do
        local event = { os.pullEvent() }
        if event[1] == "key" then
            return
        end
    end
end

-- ---------------------------------------------------------------------------
-- 收集输出内容
-- ---------------------------------------------------------------------------

local names = peripheral.getNames()
table.sort(names)

local monitors = {}
for _, name in ipairs(names) do
    if isType(name, "monitor") then
        table.insert(monitors, name)
    end
end
table.sort(monitors)

local lines = {}
local function add(line)
    table.insert(lines, line)
end

local visible = {}
for _, name in ipairs(names) do
    local okType, ptype = pcall(peripheral.getType, name)
    local typeName = okType and ptype or "?"
    if typeName == nil then
        typeName = "?"
    end
    if matches(name) or matches(typeName) then
        table.insert(visible, { name = name, type = tostring(typeName) })
    end
end

add(string.rep("=", 56))
add(string.format("CC peripherals: %d attached, %d shown", #names, #visible))
if filter ~= nil then
    add(string.format("Filter: %q (name or type)", filter))
end
add(string.rep("=", 56))

local totalMethods = 0
if #visible == 0 then
    add("No matching peripherals.")
else
    for index, entry in ipairs(visible) do
        local okMethods, methods = pcall(peripheral.getMethods, entry.name)
        if not okMethods or type(methods) ~= "table" then
            methods = {}
        end
        table.sort(methods)
        totalMethods = totalMethods + #methods

        add("")
        add(string.format("[%d] %s", index, entry.name))
        add(string.format("    type: %s", entry.type))
        add(string.format("    methods: %d", #methods))
        for i, method in ipairs(methods) do
            add(string.format("      %2d. %s", i, tostring(method)))
        end
        if #methods == 0 then
            add("      (no methods)")
        end
    end
    add("")
    add(string.rep("-", 56))
    add(string.format("Total: %d peripherals, %d methods", #visible, totalMethods))
end

-- ---------------------------------------------------------------------------
-- 输出：优先显示器，其次终端
-- ---------------------------------------------------------------------------

local monitor = nil
local monitorName = nil
if #monitors > 0 then
    monitorName = monitors[1]
    local ok, wrapped = pcall(peripheral.wrap, monitorName)
    if ok and type(wrapped) == "table" and wrapped.getSize ~= nil then
        monitor = wrapped
    end
end

if monitor ~= nil then
    -- 显示器：0.5 缩放能显示更多字符，失败则忽略
    pcall(function()
        monitor.setTextScale(0.5)
    end)

    local width, height = monitor.getSize()
    local perPage = math.max(1, height - 1)
    local pageCount = math.max(1, math.ceil(#lines / perPage))

    term.clear()
    term.setCursorPos(1, 1)
    term.write(string.format("Output: monitor %s (%d monitor(s))", tostring(monitorName), #monitors))

    for page = 1, pageCount do
        monitor.clear()
        monitor.setCursorPos(1, 1)
        local first = (page - 1) * perPage + 1
        local last = math.min(#lines, page * perPage)
        for i = first, last do
            monitor.write(lines[i])
            if i < last then
                monitor.write("\n")
            end
        end
        if pageCount > 1 then
            monitor.setCursorPos(1, height)
            monitor.write(string.format("-- page %d/%d --", page, pageCount))
        end

        if page < pageCount then
            term.clear()
            term.setCursorPos(1, 1)
            term.write(string.format("Monitor %s: page %d/%d, press any key (Ctrl+T to exit)",
                    tostring(monitorName), page, pageCount))
            waitKey()
        end
    end
else
    -- 没有显示器：直接输出到终端（终端自带滚动）
    for _, line in ipairs(lines) do
        print(line)
    end
end