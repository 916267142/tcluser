import socket
import struct
from ipaddress import IPv4Network
from ipaddress import ip_address
from ipaddress import ip_network


def combine_range_group(range_group):
    merge_range = []
    for curr in range_group:
        merge_range.append(combine_range(curr))
    return merge_range


def combine_range(range_list):
    range_list = sorted(range_list, key=lambda x: x[0])
    merge_range = []
    last_range = None
    for curr in range_list:
        if last_range is None:
            last_range = curr
            continue
        if last_range[1] + 1 == curr[0]:
            last_range = (last_range[0], curr[1])
        else:
            merge_range.append((last_range[0], last_range[1]))
            last_range = curr
    merge_range.append((last_range[0], last_range[1]))
    return merge_range


# if first and last can translate to a prefix, return a prefix, else return as the form of ip address
def get_prefix(first, last):
    assert first is not None and last is not None and first <= last
    curr_value = first
    i = 0
    while curr_value < last and first & (1 << i) == 0:
        curr_value = curr_value | 1 << i
        i += 1
    if curr_value == last:
        return IPv4Network(
            "{network}/{prefix_length}".format(network=ip_address(first).compressed, prefix_length=32 - i)).compressed
    else:
        return ip_address(first).compressed + '-' + ip_address(last).compressed


# convert int to ip
def int_to_ip(num):
    s = []
    for i in range(4):
        s.append(str(num % 256))
        num = int(num / 256)
    return '.'.join(s[::-1])


# get the ip format
def trans_ip(ip, mask, acl=False):
    int_ip = sum(int(v) * 256 ** (3 - i) for i, v in enumerate(ip.combine_subnet_group(".")))
    int_mask = sum(int(v) * 256 ** (3 - i) for i, v in enumerate(mask.combine_subnet_group(".")))
    if acl:
        int_mask = 2 ** 33 - 1 - int_mask
    ip_prefix = int_to_ip(int_ip & int_mask)
    return ip_prefix


# convert the prefix to range
def get_range(prefix):
    ip = prefix.combine_subnet_group("/")[0]
    mask = 32 - int(prefix.combine_subnet_group("/")[1])
    int1 = 2 ** mask - 1
    int2 = 2 ** 32 - 1 - int1
    int_ip = sum(int(v) * 256 ** (3 - i) for i, v in enumerate(ip.combine_subnet_group(".")))
    ip_first = int_ip & int2
    ip_second = int_ip | int1
    return ip_first, ip_second


# convert the prefix to range
def get_mask_range(ip, mask):
    int1 = sum(int(v) * 256 ** (3 - i) for i, v in enumerate(mask.combine_subnet_group(".")))
    int2 = 2 ** 32 - 1 - int1
    int_ip = sum(int(v) * 256 ** (3 - i) for i, v in enumerate(ip.combine_subnet_group(".")))
    ip_second = int_ip | int2
    ip_first = int_ip & int1
    return ip_first, ip_second


# the same function is compared with get_range, but it requires the last bit as 0
def get_range_network_method(prefix):
    network = ip_network(prefix)
    first_ip = network.network_address.compressed
    last_ip = network.broadcast_address.compressed
    packet_ip = socket.inet_aton(first_ip)
    network_first = struct.unpack("!L", packet_ip)[0]
    packet_ip = socket.inet_aton(last_ip)
    network_last = struct.unpack("!L", packet_ip)[0]
    return network_first, network_last


# select one from the given set of prefixes (192.168.1.1/24, 1.1.1.0-1.1.1.255) that contains the given range
def choose_one_prefix(first, last, prefix_set):
    for prefix in prefix_set:
        if '/' in prefix:
            network = ip_network(prefix)
            first_ip = network.network_address.compressed
            last_ip = network.broadcast_address.compressed
        elif '-' in prefix:
            first_ip = prefix.combine_subnet_group('-')[0]
            last_ip = prefix.combine_subnet_group('-')[1]
        else:
            continue

        packet_ip = socket.inet_aton(first_ip)
        network_first = struct.unpack("!L", packet_ip)[0]

        packet_ip = socket.inet_aton(last_ip)
        network_last = struct.unpack("!L", packet_ip)[0]

        if network_first <= first and last <= network_last:
            return prefix
    return None


if __name__ == '__main__':
    print(get_mask_range('124.69.7.123', '255.255.255.254'))
    print(get_prefix(1998773376, 1998773439))
    print(get_range('124.69.7.120/24'))
    print(get_range_network_method('124.69.7.0/24'))
    print(trans_ip('124.69.7.211', '255.255.255.0'))
    print(get_prefix(2084923102, 2084923103))  # 0.0.0.0/168
    print(get_prefix(0, 65536))  # 0.0.0.0-0.1.0.0
    print(choose_one_prefix(5, 16, ['0.0.0.0/16', '0.0.0.3-0.0.0.8']))  # 0.0.0.0/16
    print(choose_one_prefix(5, 16, ['0.0.0.3-0.0.0.20', '0.0.0.0/16']))  # 0.0.0.3-0.0.0.20

    curr_range = [(2147483648, 2147483903), (2147483904, 2147484159), (2147484160, 2147484415), (2147484416, 2147484671), (2147484672, 2147484927)]
    print(curr_range)
    print(combine_range_group([curr_range]))
