import random

from itertools import chain
from tqdm import tqdm
from core.cluster_factory import ClusterFactory
from core.group_operator import GroupOperator
from file.printer import Printer
from model.matrix_factory import SubnetMatrixFactory, MetaValue, SubnetAxisValue
from file.draw import Draw
from file.parser import Parser
from util.parameters import Parameters

class CoreProcess:
    @staticmethod
    def get_cluster_factory(subnet_matrix_factory):
        return (ClusterFactory(subnet_matrix_factory.matrix_positive),
                ClusterFactory(subnet_matrix_factory.matrix_reverse))


    @staticmethod
    def generate_group_matrix(src_groups, dst_groups, subnet_matrix_factory):
        if Parameters.merge_group:
            new_groups, subnet_matrix_factory = GroupOperator.combine_subnet_groups(src_groups, dst_groups, subnet_matrix_factory)
            src_groups = new_groups
            dst_groups = new_groups

        src_groups = GroupOperator.sort_groups(src_groups, subnet_matrix_factory.matrix_positive)
        dst_groups = GroupOperator.sort_groups(dst_groups, subnet_matrix_factory.matrix_reverse)

        group_matrix_factory = GroupOperator.generate_group_matrix(src_groups, dst_groups, subnet_matrix_factory)
        GroupOperator.repair_subnet_matrix(subnet_matrix_factory, group_matrix_factory)
        return src_groups, dst_groups, group_matrix_factory, subnet_matrix_factory


    @staticmethod
    def generate_matrix(parser, property_type, specify):
        empty_flag = True
        subnet_matrix_factory = SubnetMatrixFactory()
        policies = tqdm(parser.policy_list.policies_list['processed'], desc='convert matrix',
                        disable=Parameters.disable_process_bar)
        for policy in policies:
            meta_data = MetaValue(policy)
            src_subnet = SubnetAxisValue(policy.src_subnet_start, policy.src_subnet_end, policy.src_device,
                                         policy.src_vrf, policy.src_port)
            dst_subnet = SubnetAxisValue(policy.dst_subnet_start, policy.dst_subnet_end, policy.dst_device,
                                         policy.dst_vrf, policy.dst_port)
            if (property_type == 'all'
                    or (policy.policy_type == 'w' and policy.specifies == specify and policy.policy_type == property_type)
                    or (policy.policy_type != 'w' and policy.policy_type == property_type)
                    # or policy.policy_type == property_type
            ):
                subnet_matrix_factory.add(src_subnet, dst_subnet, meta_data)
                empty_flag = False
        if empty_flag:
            return None
        return subnet_matrix_factory


    @staticmethod
    def draw_reachability_matrix(property_type, src_groups, dst_groups, subnet_matrix_factory):
        if property_type != 'r':
            return
        # draw the matrix_positive before aggregation
        flat_src_groups = list(chain.from_iterable(src_groups))
        flat_dst_groups = list(chain.from_iterable(dst_groups))
        random.shuffle(flat_src_groups)
        random.shuffle(flat_dst_groups)
        Draw.draw_matrix([flat_src_groups], [flat_src_groups], subnet_matrix_factory,
                         Parameters.pre_aggregation_matrix_path)

        # draw the matrix_positive after aggregation
        Draw.draw_matrix(src_groups, dst_groups, subnet_matrix_factory, Parameters.post_aggregation_matrix_path)


    @staticmethod
    def generate_parser():
        parser = Parser()
        parser.refresh()

        Parameters.logger.info(f"******************************")
        if Parameters.original_files:
            parser.parse_initial_policies()
            parser.policy_list.filter_policies()
            Printer.output_processed_files(parser.policy_list.policies_list['initial'], Parameters.processed_properties_txt)
        parser.parse_processed_policies()

        lines_1, chars_1 = Parser.analyze_lines([Parameters.processed_properties_txt])
        Parameters.logger.info("---Before Aggregation---")
        Parameters.logger.info("Total Lines: " + str(lines_1))
        Parameters.logger.info("Average Chars:" + "{:.2f}".format(chars_1))
        return parser

    @staticmethod
    def generate_topology():
        parser = Parser()
        parser.refresh()
        parser.parse_topology()
        Draw.draw_topo(parser.topology_graph, Parameters.topology_visualization_path)
