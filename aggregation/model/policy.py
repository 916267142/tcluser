import numpy as np
from tqdm import tqdm

from util.parameters import Parameters


class Policy:
    src_device = str
    src_vrf = str
    src_port = str
    dst_device = str
    dst_vrf = str
    dst_port = str
    src_subnet_start = str
    src_subnet_end = str
    dst_subnet_start = str
    dst_subnet_end = str
    policy_type = str
    specifies = str
    tolerance = str

    def __str__(self):
        return (f"{self.src_device}-{self.src_vrf}:{self.src_port} {self.dst_device}-{self.dst_vrf}:{self.dst_port} "
                f"{self.src_subnet_start} {self.src_subnet_end} {self.dst_subnet_start} {self.dst_subnet_end} "
                f"{self.policy_type} {self.specifies} {self.tolerance}")

class PolicyList:
    policies_list = {
        "initial": [],
        "processed": [],
        "r": [],
        "w": [],
        "l": []
    }

    selected_waypoints = None

    def add_initial_policy(self, policy):
        self.policies_list["initial"].append(policy)

    def filter_policies(self):
        new_policies_list = []
        waypoint_to_property = {}
        policies = tqdm(self.policies_list['initial'], desc='filter out properties', disable=Parameters.disable_process_bar)
        for policy in policies:
            if policy.policy_type[0] not in Parameters.policy_type:
                continue
            # we filter out the waypoint policies whose src or dst is equal to the waypoint
            if policy.policy_type == 'waypoint' and (policy.src_device + '-' + policy.src_vrf == policy.specifies
                                                     or policy.dst_device  + '-' + policy.dst_vrf == policy.specifies):
                continue
            # we filter out the policies of which the length of prefixes is less than 31
            if int(policy.src_subnet_end) - int(policy.src_subnet_start) <= 2 or int(policy.dst_subnet_end) - int(policy.dst_subnet_start) <= 2:
                continue
            # we filter out the policies that src device is equal to the dst device
            if policy.src_device + '-' + policy.src_vrf == policy.dst_device  + '-' + policy.dst_vrf:
                continue
            if policy.policy_type == 'loadbalance':
                policy.specifies = '2'

            if policy.policy_type == 'waypoint':
                if policy.specifies not in waypoint_to_property:
                    waypoint_to_property[policy.specifies] = []
                if policy not in waypoint_to_property[policy.specifies]:
                    if policy.tolerance != 'mf0':
                        waypoint_to_property[policy.specifies].append(policy)
            else:
                new_policies_list.append(policy)

        # select 'number' waypoints
        if 'w' in Parameters.policy_type:
            waypoints = PolicyList.select_waypoint(waypoint_to_property, Parameters.waypoints)
            for top_waypoint in waypoints:
                for element in waypoint_to_property[top_waypoint]:
                    new_policies_list.append(element)
            self.selected_waypoints = waypoints
        self.policies_list['initial'] = new_policies_list

    def get_properties(self, property_type, specifies):
        new_policies_list = []
        policies = tqdm(self.policies_list['initial'], desc='filter out properties', disable=Parameters.disable_process_bar)
        for policy in policies:
            if policy.policy_type[0] == property_type:
                if property_type == 'w' and policy.specifies == specifies or property_type != 'w':
                    new_policies_list.append(policy)
        return new_policies_list

    def add_processed_policy(self, policy):
        self.policies_list["processed"].append(policy)
        self.policies_list[policy.policy_type].append(policy)

    @staticmethod
    def select_waypoint(waypoints, number):
        waypoint_counts = {k: len(v) for k, v in waypoints.items() if len(v) > 0}
        sorted_waypoints = sorted(waypoint_counts.items(), key=lambda item: item[1], reverse=True)
        return [waypoint for waypoint, count in sorted_waypoints[:number]]

        # waypoint_counts = {k: len(v) for k, v in waypoints.items() if len(v) > 0}
        # array_values = np.array(list(waypoint_counts.values()))
        # median = np.median(array_values)
        # distances = np.abs(array_values - median)
        # indices = np.argsort(distances)[:number]
        # return [list(waypoint_counts.keys())[i] for i in indices]
