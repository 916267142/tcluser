from scipy.cluster.hierarchy import fcluster
from scipy.cluster.hierarchy import dendrogram
from matplotlib import pyplot as plt
from scipy.cluster.hierarchy import inconsistent, linkage
from scipy import stats
from kneed import KneeLocator
import numpy as np


class ClusterCore:
    def __init__(self):
        self.linkage_matrix = None
        self.elbow = None

    def get_vector_ins(self, input_vector):
        self.linkage_matrix = linkage(input_vector, method='complete', metric='cityblock')
        ins_matrix = inconsistent(self.linkage_matrix, d=len(self.linkage_matrix))
        ins_vector = list(v[3] for v in ins_matrix)
        ins_vector = sorted(ins_vector)
        return ins_vector

    def get_vector_dis(self, input_vector):
        self.linkage_matrix = linkage(input_vector, method='complete', metric='cityblock')
        ins_vector = list(v[2] for v in self.linkage_matrix)
        ins_vector = sorted(ins_vector)
        return ins_vector

    def get_knee_dis(self, vector):
        if len(vector) <= 9:
            return 1000

        x = [i for i in range(1, len(vector) + 1)]
        y = vector
        # for i in vector:
        #     print(i)
        self.elbow = KneeLocator(x, y, S=0.5, curve="convex", direction="increasing")
        knee_x = self.elbow.knee
        knee_y = y[x.index(knee_x)] if knee_x in x else None
        return knee_y

    def get_knee_ins(self, vector):
        freq = stats.relfreq(vector, numbins=len(vector))
        x = ClusterCore.convert_vector_format(freq)
        y = np.cumsum(freq.frequency)
        self.elbow = KneeLocator(x, y, S=0.01, curve="convex", direction="increasing")
        return self.elbow.knee

    def get_group_ins(self, t):
        return fcluster(self.linkage_matrix, t=t, criterion='inconsistent', depth=2)

    def get_group_dis(self, t):
        return fcluster(self.linkage_matrix, t=t, criterion='distance', depth=len(self.linkage_matrix))

    @classmethod
    def convert_vector_format(cls, x):
        return x.lowerlimit + np.linspace(0, x.binsize * x.frequency.size, x.frequency.size)

    def show_elbow_figure(self, path):
        self.elbow.plot_knee()
        plt.savefig(path)

    def show_hierarchy_figure(self, path):
        plt.figure(figsize=(7, 5))
        dendrogram(self.linkage_matrix)
        plt.savefig(path)
