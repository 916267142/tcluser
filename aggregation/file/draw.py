from pyecharts.charts import Graph
from pyecharts.globals import ThemeType
from util.parameters import Parameters
from util.prefix_tools import get_prefix
import pandas as pd
import pyecharts.options as opts
import plotly.graph_objects as go
import plotly


class Draw:
    @staticmethod
    def create_axis(groups):
        axis = []
        for i, group in enumerate(groups, start=1):
            axis.extend(get_prefix(subnet.start, subnet.end) for subnet in group)
            if Parameters.draw_line:
                axis.append(f'line{i}')
        if Parameters.draw_line:
            axis.pop()  # Remove the last 'line' element if `draw_line` is set
        return axis

    @staticmethod
    def draw_matrix(groups1, groups2, matrix, output_path=None):
        x_axis = Draw.create_axis(groups1)
        y_axis = Draw.create_axis(groups2)

        table = pd.DataFrame(data=None, index=x_axis, columns=y_axis)

        table.loc[:, :] = 0

        for src in matrix.matrix_positive.keys():
            for dst in matrix.matrix_positive[src]:
                meta_values = matrix.get(src, dst)
                if meta_values.one_element().type == 'r':
                    table.loc[get_prefix(src.start, src.end), get_prefix(dst.start, dst.end)] = \
                        1 if Parameters.max_tolerance == 0 \
                        else meta_values.one_element().tolerance * 0.5 / Parameters.max_tolerance + 0.5

        for axis in x_axis:
            if 'line' in axis:
                table.loc[axis] = 1 / 2

        for axis in y_axis:
            if 'line' in axis:
                table.loc[:, axis] = 1 / 2

        fig = go.Figure(data=go.Heatmap(
            x=x_axis,
            y=y_axis,
            z=table.transpose(),
            colorscale='RdBu'
        ))
        fig.update_layout(
            xaxis=dict(showticklabels=False),
            yaxis=dict(showticklabels=False)
        )
        fig.update_layout(
            coloraxis_colorbar=dict(
                tickvals=[0, 0.5, 1],
                ticktext=['Low', 'Medium', 'High'],
                ticks='inside',
            ),
        )

        if output_path is not None:
            plotly.offline.plot(fig, filename=output_path)

    @staticmethod
    def draw_topo(graph, output_path=None):
        nodes = []
        links = []
        for i in graph.edges:
            links.append({'source': i[0], 'target': i[1], 'symbolSize': 12})
        for node in graph.nodes:
            nodes.append({'name': node, 'symbolSize': 10})
        graph = (
            Graph(init_opts=opts.InitOpts(width="1920px", height="1080px", theme=ThemeType.LIGHT))
            .add("",
                 nodes=nodes,
                 links=links,
                 is_draggable=True,
                 repulsion=500,
                 gravity=0.2,
                 label_opts=opts.LabelOpts(is_show=True, position="top"),
                 linestyle_opts=opts.LineStyleOpts(width=1.4))
            .set_global_opts(title_opts=opts.TitleOpts(title="topology"))
        )
        if output_path is not None:
            graph.render(output_path)
