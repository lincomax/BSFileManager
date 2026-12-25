# Prints the centre of the first thing on screen with this text or description, from a uiautomator dump on stdin. Something that can be tapped wins over a plain label.
import re, sys
import xml.etree.ElementTree as ET

wanted = sys.argv[1].lower()
found = [node for node in ET.fromstring(sys.stdin.read()).iter('node')
         if wanted in (node.get('text', '').lower(), node.get('content-desc', '').lower())]
found.sort(key=lambda node: node.get('clickable') != 'true')
if found:
    x1, y1, x2, y2 = map(int, re.findall(r'\d+', found[0].get('bounds')))
    print((x1 + x2) // 2, (y1 + y2) // 2)
