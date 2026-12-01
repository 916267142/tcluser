from core.core_process import CoreProcess
from core.statistics_operator import StatisticsOperator
from file.printer import Printer
from util.parameters import Parameters

class CoreRunner:
    def __init__(self, parser, property_type, specify):
        self.parser = parser
        self.property_type = property_type
        self.specify = specify
        self.subnet_matrix = CoreProcess.generate_matrix(self.parser, self.property_type, self.specify)
        if self.subnet_matrix is not None:
            self.src_cluster, self.dst_cluster = CoreProcess.get_cluster_factory(self.subnet_matrix)


    def knee_running(self):
        src_threshold = self.src_cluster.get_knee()
        dst_threshold = self.dst_cluster.get_knee()
        min_inclusion_number, min_exclusion_number = self.__one_running(src_threshold, dst_threshold)
        return src_threshold, dst_threshold, min_inclusion_number, min_exclusion_number


    def enumerate_running(self, end=False):
        if self.subnet_matrix is None:
            return 0, 0, 0, 0

        min_results = 1e8
        src_threshold = None
        dst_threshold = None
        min_inclusion_number = 0
        min_exclusion_number = 0
        first = True

        for src_knee in range(0, 400, 1):
            dst_knee = src_knee
            inclusion_number, exclusion_number = self.__one_running(src_knee, dst_knee)

            if not end:
                write_way = 'w' if first else 'a'
                with open(Parameters.output_path + 'threshold', write_way) as file:
                    file.write(f"{src_knee} {dst_knee} {inclusion_number} {exclusion_number}\n")
                first = False
            print(f"{src_knee} {dst_knee} {inclusion_number} {exclusion_number}")

            if inclusion_number + exclusion_number < min_results:
                src_threshold = src_knee
                dst_threshold = dst_knee
                min_results = inclusion_number + exclusion_number
                min_inclusion_number = inclusion_number
                min_exclusion_number = exclusion_number
            elif inclusion_number + exclusion_number > min_results != 1e8 and end:
                break

        return src_threshold, dst_threshold, min_inclusion_number, min_exclusion_number


    def __one_running(self, src_knee, dst_knee):
        src_groups = self.src_cluster.get_group(src_knee)
        dst_groups = self.dst_cluster.get_group(dst_knee)
        src_groups, dst_groups, group_matrix_factory, subnet_matrix_factory = CoreProcess.generate_group_matrix(src_groups, dst_groups, self.subnet_matrix)
        statistics = StatisticsOperator()
        exclusion_number = statistics.get_exception(subnet_matrix_factory, group_matrix_factory)
        inclusion_number = 0
        if src_groups is not None:
            inclusion_number = Printer.output_simple_results_len(src_groups, dst_groups, group_matrix_factory)
        return inclusion_number, exclusion_number


    def draw_matrix(self, src_knee, dst_knee):
        src_groups = self.src_cluster.get_group(src_knee)
        dst_groups = self.dst_cluster.get_group(dst_knee)
        src_groups, dst_groups, group_matrix_factory, subnet_matrix_factory = CoreProcess.generate_group_matrix(
            src_groups, dst_groups, self.subnet_matrix)
        CoreProcess.draw_reachability_matrix('r', src_groups, dst_groups, subnet_matrix_factory)


    def print_spec(self, src_knee, dst_knee, path):
        src_groups = self.src_cluster.get_group(src_knee)
        dst_groups = self.dst_cluster.get_group(dst_knee)
        src_groups, dst_groups, group_matrix_factory, subnet_matrix_factory = CoreProcess.generate_group_matrix(
            src_groups, dst_groups, self.subnet_matrix)
        Printer.output_simple_results(src_groups, dst_groups, group_matrix_factory, path)
