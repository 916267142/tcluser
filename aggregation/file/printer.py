import json
from tqdm import tqdm

from util.parameters import Parameters
from util.prefix_tools import get_prefix


class Printer:
    @staticmethod
    def output_simple_results(src_groups, dst_groups, group_matrix, path):
        specification = Printer.generate_high_level_specification(src_groups, dst_groups, group_matrix)
        with open(path, 'w') as writer:
            # noinspection PyTypeChecker
            json.dump(specification, writer, indent=4)


    @staticmethod
    def output_simple_results_len(src_groups, dst_groups, group_matrix):
        specification = Printer.generate_high_level_specification(src_groups, dst_groups, group_matrix)
        json_str = json.dumps(specification, indent=4)
        line_count = len(json_str.splitlines())
        return line_count


    @staticmethod
    def generate_high_level_specification(src_groups, dst_groups, group_matrix):
        printer = Printer()
        if Parameters.merge_group:
            result = {'groups': printer.__get_subnets(src_groups, 'sub'), 'properties': {}}
        else:
            result = {'groups': printer.__get_subnets(src_groups, 'src') |
                                printer.__get_subnets(dst_groups, 'dst'), 'properties': {}}

        properties = []
        # row_groups = tqdm(group_matrix.get_row(), desc='output simple results', disable=Parameters.disable_process_bar)
        for src_group_id, src_group in enumerate(group_matrix.get_row(), start=1):
            for dst_group_id, dst_group in enumerate(group_matrix.get_col(), start=1):
                if group_matrix.check(src_group, dst_group):
                    prefix = "sub" if Parameters.merge_group else "src"
                    suffix = "sub" if Parameters.merge_group else "dst"
                    properties.append(
                        f"{prefix}{src_group_id}->{suffix}{dst_group_id} {group_matrix.get(src_group, dst_group)}")

        result['properties'] = properties
        return result


    @staticmethod
    def output_processed_files(properties, file_path):
        with open(file_path, 'w') as file:
            for element in properties:
                file.write(str(element) + '\n')

    @classmethod
    def display_subnets(cls, src_groups, dst_groups, new_groups):
        Parameters.logger.debug("---Combine Information---")
        Parameters.logger.debug("src subnet:" + str(cls.__get_ele_num(src_groups)))
        Parameters.logger.debug("dst subnet:" + str(cls.__get_ele_num(dst_groups)))
        Parameters.logger.debug("new subnet:" + str(cls.__get_ele_num(new_groups)))
        Parameters.logger.debug("src groups:" + str(len(src_groups)))
        Parameters.logger.debug("dst groups:" + str(len(dst_groups)))
        Parameters.logger.debug("new groups:" + str(len(new_groups)))


    @staticmethod
    def __get_subnets(groups, property_type):
        # assert subnet_type == 'source' or subnet_type == 'destination'
        group_id = 0
        subnets = {}
        for group in groups:
            group_id += 1
            for subnet in group:
                name_group_id = property_type + str(group_id)
                if name_group_id not in subnets:
                    subnets[name_group_id] = []
                subnets[name_group_id].append(f"{subnet.device} {subnet.port} {get_prefix(subnet.start, subnet.end)}")
        return subnets

    @classmethod
    def __get_ele_num(cls, groups):
        return (lambda x: sum(len(ele) for ele in x))(groups)
