import logging

BLACK = "\033[30m"
RESET = "\033[0m"

class Logger:
    def __init__(self, file_path):
        self.logger = logging.getLogger('logger')
        self.logger.setLevel(logging.DEBUG)

        console_handler = logging.StreamHandler()
        console_handler.setLevel(logging.DEBUG)

        file_handler = logging.FileHandler(file_path)
        file_handler.setLevel(logging.INFO)

        console_formatter = logging.Formatter(f"{BLACK}{'%(asctime)s - %(name)s - %(levelname)s - %(message)s'}{RESET}")
        console_handler.setFormatter(console_formatter)

        file_formatter = logging.Formatter('%(asctime)s - %(name)s - %(levelname)s - %(message)s')
        file_handler.setFormatter(file_formatter)

        self.logger.addHandler(console_handler)
        self.logger.addHandler(file_handler)

    def debug(self, string):
        self.logger.debug(string)

    def info(self, string):
        self.logger.info(string)

    def warning(self, string):
        self.logger.warning(string)

    def error(self, string):
        self.logger.error(string)

    def critical(self, string):
        self.logger.critical(string)

    def set_level(self, level):
        self.logger.setLevel(level)