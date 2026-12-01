from collections import defaultdict
from itertools import product
from model.matrix_factory import SubnetMatrixFactory, GroupAxisValue, GroupMatrixFactory, SubnetAxisValue
from file.printer import Printer
from model.ec import ECs


class GroupOperator:

    @classmethod
    def sort_groups(cls, subnet_groups, matrix):
        group_scores = [(tuple(subnet_group), SubnetMatrixFactory.number(matrix, subnet_group[0]))
                        for subnet_group in subnet_groups]
        sorted_groups = sorted(group_scores, key=lambda x: x[1], reverse=True)
        return [list(subnet_group) for subnet_group, _ in sorted_groups]


    @classmethod
    def generate_group_matrix(cls, src_groups, dst_groups, subnet_matrix_factory):
        group_matrix_factory = GroupMatrixFactory()
        # src_groups = tqdm(src_groups, desc='generate group matrix', disable=Parameters.disable_process_bar)
        for src_group in src_groups:
            for dst_group in dst_groups:
                meta_to_specifies = defaultdict(int)

                # Count occurrences of meta values for each combination of source and destination
                for src_subnet, dst_subnet in product(src_group, dst_group):
                    if subnet_matrix_factory.check(src_subnet, dst_subnet):
                        meta_to_specifies[subnet_matrix_factory.get(src_subnet, dst_subnet)] += 1

                # Find the meta value with the highest occurrence
                if meta_to_specifies:
                    meta_values = max(meta_to_specifies, key=meta_to_specifies.get)
                    for meta_value in meta_values.meta_values:
                        group_matrix_factory.add(GroupAxisValue(src_group), GroupAxisValue(dst_group), meta_value)
        return group_matrix_factory


    @classmethod
    def repair_subnet_matrix(cls, subnet_matrix_factory, group_matrix_factory):
        src_groups = group_matrix_factory.get_row()
        dst_groups = group_matrix_factory.get_col()
        for src_group, dst_group in product(src_groups, dst_groups):
            for src_subnet, dst_subnet in product(src_group.groups, dst_group.groups):
                if src_subnet.device == dst_subnet.device:
                    if group_matrix_factory.check(src_group, dst_group):
                        for meta_value in group_matrix_factory.get(src_group, dst_group).meta_values:
                            subnet_matrix_factory.add(src_subnet, dst_subnet, meta_value)


    @classmethod
    def combine_subnet_groups(cls, src_groups, dst_groups, subnet_matrix_factory):
        # Step1. get the new subnets with the range format, and map : subnet -> group_id
        new_subnets_range, src_group_set, dst_group_set = cls.__get_new_subnets(src_groups, dst_groups)
        # Step2. get the new groups
        new_subnets, new_groups, src_group_map, dst_group_map = cls.__get_new_groups(new_subnets_range, src_group_set, dst_group_set)
        # Step3. get the new matrix
        new_matrix = cls.__get_new_matrix(new_subnets, src_group_map, dst_group_map, subnet_matrix_factory)

        Printer.display_subnets(src_groups, dst_groups, new_groups)
        return new_groups, new_matrix


    @classmethod
    def __convert_groups_to_set(cls, groups_list):
        group_id = 0
        group_set = set()
        for subnets in groups_list:
            group_id += 1
            for subnet in subnets:
                group_set.add((subnet, group_id))
        return group_set


    @classmethod
    def __get_new_subnets(cls, old_src_groups, old_dst_groups):
        ec = ECs()
        for subnets in old_src_groups:
            for subnet in subnets:
                ec.add_ec(subnet.start, subnet.end)

        for subnets in old_dst_groups:
            for subnet in subnets:
                ec.add_ec(subnet.start, subnet.end)

        new_subnets = ec.get_ecs()
        src_group_set = GroupOperator.__convert_groups_to_set(old_src_groups)
        dst_group_set = GroupOperator.__convert_groups_to_set(old_dst_groups)
        return new_subnets, src_group_set, dst_group_set


    @classmethod
    def create_new_subnet(cls, subnet_range, group_set, group_map):
        for old_subnet in group_set:
            if old_subnet[0].start <= subnet_range[0] and subnet_range[1] <= old_subnet[0].end:
                new_subnet = SubnetAxisValue(old_subnet[0].start, old_subnet[0].end, old_subnet[0].device,
                                             old_subnet[0].vrf, old_subnet[0].port)
                group_map[new_subnet] = old_subnet
                return new_subnet
        return None


    @classmethod
    def __get_new_groups(cls, new_subnets_range, src_group_set, dst_group_set):
        src_group_map = {}
        dst_group_map = {}
        new_subnets = set()
        for subnet_range in new_subnets_range:
            new_subnet_src = cls.create_new_subnet(subnet_range, src_group_set, src_group_map)
            if new_subnet_src:
                new_subnets.add(new_subnet_src)

            new_subnet_dst = cls.create_new_subnet(subnet_range, dst_group_set, dst_group_map)
            if new_subnet_dst:
                new_subnets.add(new_subnet_dst)
        new_subnets = sorted(new_subnets, key=lambda x: x.start, reverse=True)

        new_groups = []
        visit_group = set()
        for subnet in new_subnets:
            if subnet not in visit_group:
                visit_group.add(subnet)
                group = [subnet]
                for subnet2 in new_subnets:
                    if subnet2 not in visit_group:
                        if subnet not in src_group_map and subnet2 not in src_group_map and subnet in dst_group_map and subnet2 in dst_group_map:
                            if dst_group_map[subnet][1] == dst_group_map[subnet2][1]:
                                group.append(subnet2)
                                visit_group.add(subnet2)

                        if subnet not in dst_group_map and subnet2 not in dst_group_map and subnet in src_group_map and subnet2 in src_group_map:
                            if src_group_map[subnet][1] == src_group_map[subnet2][1]:
                                group.append(subnet2)
                                visit_group.add(subnet2)

                        if (subnet in src_group_map and subnet in dst_group_map and subnet2 in src_group_map and subnet2 in dst_group_map and
                                src_group_map[subnet][1] == src_group_map[subnet2][1] and dst_group_map[subnet][1] == dst_group_map[subnet2][1]):
                            group.append(subnet2)
                            visit_group.add(subnet2)
                new_groups.append(group)
        return new_subnets, new_groups, src_group_map, dst_group_map


    @classmethod
    def __get_new_matrix(cls, new_subnets, src_group_map, dst_group_map, subnet_matrix_factory):
        new_subnet_matrix_factory = SubnetMatrixFactory()
        for src_subnet, dst_subnet in product(new_subnets, new_subnets):
            if src_subnet not in src_group_map or dst_subnet not in dst_group_map:
                continue
            old_src_subnet = src_group_map[src_subnet][0]
            old_dst_subnet = dst_group_map[dst_subnet][0]
            if subnet_matrix_factory.check(old_src_subnet, old_dst_subnet):
                for meta_value in subnet_matrix_factory.get(old_src_subnet, old_dst_subnet).meta_values:
                    new_subnet_matrix_factory.add(src_subnet, dst_subnet, meta_value)
        return new_subnet_matrix_factory
