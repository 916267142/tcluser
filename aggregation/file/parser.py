import logging
import os.path

import networkx as nx
import pandas as pd
from tqdm import tqdm

from model.policy import PolicyList, Policy
from util.logger import Logger
from util.parameters import Parameters


class Parser:
    policy_list = PolicyList()
    topology_graph = nx.Graph()


    @classmethod
    def refresh(cls):
        # input path
        Parameters.policy_path = Parameters.work_path + 'policy.txt'
        Parameters.topology_path = Parameters.work_path + 'topology.txt'

        # output path
        Parameters.output_path = Parameters.work_path + 'aggregation_result/'
        if not os.path.exists(Parameters.output_path):
            os.mkdir(Parameters.output_path)

        Parameters.processed_properties_txt = Parameters.output_path + 'processed_properties_txt'
        Parameters.aggregation_properties_json = Parameters.output_path + 'aggregation_properties_json'
        Parameters.pre_aggregation_matrix_path = Parameters.output_path + 'pre_matrix.html'
        Parameters.post_aggregation_matrix_path = Parameters.output_path + 'post_matrix.html'
        Parameters.topology_visualization_path = Parameters.output_path + 'topology.html'
        Parameters.logger = Logger(Parameters.output_path + 'summarize.txt')
        Parameters.logger.set_level(logging.INFO)


    @classmethod
    def parse_policies(cls, file_path, add_policy_func, tolerance_func, policy_type_func):
        names = [
            'src_device', 'src_port', 'dst_device', 'dst_port',
            'src_subnet_start', 'src_subnet_end', 'dst_subnet_start',
            'dst_subnet_end', 'policy_type', 'specifies', 'tolerance'
        ]
        policies = pd.read_csv(file_path, sep=' |:', names=names, engine='python')
        policies = policies.loc[policies['policy_type'].str[0].isin(Parameters.policy_type)]
        rows = tqdm(policies.itertuples(), total=len(policies), desc='parse property file', disable=Parameters.disable_process_bar)
        for row in rows:
            policy = Policy()
            policy.src_device, policy.src_vrf = getattr(row, 'src_device').rsplit('-', 1)
            policy.src_port = getattr(row, 'src_port')
            policy.dst_device, policy.dst_vrf = getattr(row, 'dst_device').rsplit('-', 1)
            policy.dst_port = getattr(row, 'dst_port')
            policy.src_subnet_start = getattr(row, 'src_subnet_start')
            policy.src_subnet_end = getattr(row, 'src_subnet_end')
            policy.dst_subnet_start = getattr(row, 'dst_subnet_start')
            policy.dst_subnet_end = getattr(row, 'dst_subnet_end')
            policy.policy_type = policy_type_func(row)
            policy.specifies = getattr(row, 'specifies')
            policy.tolerance = tolerance_func(row)

            add_policy_func(policy)

    @classmethod
    def parse_initial_policies(cls):
        cls.parse_policies(
            file_path=Parameters.policy_path,
            add_policy_func=cls.policy_list.add_initial_policy,
            tolerance_func=lambda row: getattr(row, 'tolerance'),
            policy_type_func=lambda row: getattr(row, 'policy_type')
        )

    @classmethod
    def parse_processed_policies(cls):
        cls.parse_policies(
            file_path=Parameters.processed_properties_txt,
            add_policy_func=cls.policy_list.add_processed_policy,
            tolerance_func=lambda row: min(Parameters.max_tolerance, int(getattr(row, 'tolerance')[2:])),
            policy_type_func=lambda row: getattr(row, 'policy_type')[0]
        )

    @classmethod
    def parse_topology(cls):
            with open(Parameters.topology_path, 'r') as reader:
                lines = reader.readlines()
                for line in lines:
                    node1 = line.split(':')[0][1:]
                    node2 = line.split(' ')[1].split(':')[0]
                    cls.topology_graph.add_edge(node1, node2)


    @classmethod
    def analyze_lines(cls, file_paths):
        try:
            lines_count = 0
            total_characters = 0
            for file_path in file_paths:
                with open(file_path, 'r', encoding='utf-8') as file:
                    lines = file.readlines()
                    lines_count += len(lines)
                    total_characters += sum(len(line) for line in lines)
            average_characters = total_characters / lines_count if lines_count > 0 else 0
            return lines_count, average_characters
        except FileNotFoundError:
            print("file is not found")
