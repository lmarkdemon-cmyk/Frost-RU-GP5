"""Read the Classic Bluetooth scan mode of an R15.1 controller over USB MIDI."""
import json, struct, time
import r15_status

def decode(data):
    if not data or len(data)!=28 or data[:4]!=bytes.fromhex('7e 3f 02 0f'):
        raise ValueError('Нет ответа диагностики R15.1')
    keys=('mode','requested','waiting','consecutive_attempts','confirmations',
          'requests','rejected','last_change_ms','uptime_ms')
    info=dict(zip(keys,struct.unpack('<4B5I',data[4:])))
    info['mode_label']={0:'hidden',1:'discoverable',2:'connectable',3:'discoverable and connectable',255:'pending'}.get(info['mode'],'unknown')
    return info

def read(link,ask):
    return decode(ask(link,bytes.fromhex('7e 3f 10'),bytes.fromhex('7e 3f 02 0f'),1.5))

if __name__=='__main__':
    import gp5tool as gp
    ports=gp.MidiPorts()
    link=ports.open(r15_status.select_port(ports,gp.OPEN_PORT,None))
    try:
        time.sleep(.35)
        print(json.dumps(read(link,gp.ask),indent=2))
    finally:
        link.close()
