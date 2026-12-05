import re
import sys
import xml.etree.ElementTree as ET

path, needle = sys.argv[1], sys.argv[2].lower()
root = ET.parse(path).getroot()
found = None
for node in root.iter("node"):
    text = (node.attrib.get("text", "") + " " + node.attrib.get("content-desc", "")).lower()
    if needle in text and node.attrib.get("bounds"):
        found = node.attrib["bounds"]
        break
if not found:
    print("")
    sys.exit(0)
nums = [int(x) for x in re.findall(r"\d+", found)]
if len(nums) != 4:
    print("")
    sys.exit(0)
x = (nums[0] + nums[2]) // 2
y = (nums[1] + nums[3]) // 2
print(x, y)
