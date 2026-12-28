# Prints the centre of the first thing on screen with this text or description, from a uiautomator dump on stdin. Something that can be tapped wins over a plain label. Also finds id/name, and a second argument like focused or checked only finds what is.
import re, sys
import xml.etree.ElementTree as ET

wanted = sys.argv[1].lower()
state = sys.argv[2] if len(sys.argv) > 2 else ''


def matches(node):
    if state and node.get(state) != 'true':
        return False
    if wanted.startswith('id/'):
        return node.get('resource-id', '').lower().endswith(':' + wanted)
    return wanted in (node.get('text', '').lower(), node.get('content-desc', '').lower())


found = [node for node in ET.fromstring(sys.stdin.read()).iter('node') if matches(node)]
found.sort(key=lambda node: node.get('clickable') != 'true')
if found:
    x1, y1, x2, y2 = map(int, re.findall(r'\d+', found[0].get('bounds')))
    print((x1 + x2) // 2, (y1 + y2) // 2)
