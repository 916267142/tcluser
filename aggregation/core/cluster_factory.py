from tqdm import tqdm
from core.cluster_core import ClusterCore
from model.matrix_factory import SubnetMatrixFactory
from util.parameters import Parameters


class ClusterFactory:
    graph_id = 0


    def __init__(self, matrix):
        self.subnet_id = {}
        self.cluster = ClusterCore()
        self.ins_vector = []
        self.__cluster(matrix)


    def __cluster(self, matrix):
        distance_matrix = []
        keys = tqdm(matrix.keys(), desc='hierarchy cluster subnets', disable=Parameters.disable_process_bar)
        for i, subnet_1 in enumerate(keys):
            self.subnet_id[i] = subnet_1
            for j, subnet_2 in enumerate(matrix.keys()):
                if j > i:
                    distance_matrix.append(SubnetMatrixFactory.distance(matrix, subnet_1, subnet_2))

        self.cluster = ClusterCore()
        self.ins_vector = self.cluster.get_vector_dis(distance_matrix)


    def get_knee(self):
        knee = self.cluster.get_knee_dis(self.ins_vector)
        Parameters.logger.info('knee : ' + str(knee))
        if Parameters.draw_kneed:
            self.cluster.show_elbow_figure(Parameters.output_path + '/knee_' + str(self.__class__.graph_id) + '.jpg')
            self.cluster.show_hierarchy_figure(Parameters.output_path + '/hierarchy_' + str(self.__class__.graph_id) + '.jpg')
            self.__class__.graph_id += 1
        return knee


    def get_group(self, threshold):
        group = self.cluster.get_group_dis(threshold)

        new_group = [[] for _ in range(max(group))]
        for i in range(len(group)):
            new_group[group[i] - 1].append(self.subnet_id[i])
        return new_group

