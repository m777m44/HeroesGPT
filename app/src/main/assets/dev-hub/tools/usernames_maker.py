import secrets
import string
import os
import sys
import time

class Colors:
    RESET = "\033[0m"
    RED = "\033[91m"
    GREEN = "\033[92m"
    YELLOW = "\033[93m"
    BLUE = "\033[94m"
    CYAN = "\033[96m"
    WHITE = "\033[97m"
    BOLD = "\033[1m"
    MAGENTA = "\033[95m"

ALPHABET = string.ascii_lowercase + string.digits
FIRST_CHARACTERS = string.ascii_lowercase
MIN_LENGTH = 3
MAX_LENGTH = 20
MAX_GENERATION = 10000000

def clear():
    os.system("cls" if os.name == "nt" else "clear")

def banner():
    print(f"""{Colors.CYAN}{Colors.BOLD}
██╗  ██╗ █████╗ ██╗  ██╗ █████╗ ██████╗  ██████╗ ████████╗
██║ ██╔╝██╔══██╗██║ ██╔╝██╔══██╗██╔══██╗██╔═══██╗╚══██╔══╝
█████╔╝ ███████║█████╔╝ ███████║██████╔╝██║   ██║   ██║
██╔═██╗ ██╔══██║██╔═██╗ ██╔══██╗██╔══██╗██║   ██║   ██║
██║  ██╗██║  ██║██║  ██╗██║  ██║██║  ██║╚██████╔╝   ██║
╚═╝  ╚═╝╚═╝  ╚═╝╚═╝  ╚═╝╚═╝  ╚═╝╚═╝  ╚═╝ ╚═════╝    ╚═╝
{Colors.RESET}
{Colors.MAGENTA}             USERNAMES MAKER v1.0
{Colors.WHITE}          Universal Username Generator
{Colors.CYAN}========================================================
{Colors.RESET}""")

def ask_integer(label, minimum, maximum):
    while True:
        try:
            value = int(input(f"{Colors.YELLOW}[?] {label}: {Colors.WHITE}"))
            if minimum <= value <= maximum:
                return value
            print(f"{Colors.RED}[!] Enter a value between {minimum:,} and {maximum:,}.{Colors.RESET}")
        except ValueError:
            print(f"{Colors.RED}[!] Invalid number.{Colors.RESET}")

def get_capacity(min_length, max_length):
    return sum(26 * (36 ** (length - 1)) for length in range(min_length, max_length + 1))

def username_from_rank(rank, length):
    suffix_space = 36 ** (length - 1)
    first_index, suffix_value = divmod(rank, suffix_space)
    characters = []
    for _ in range(length - 1):
        suffix_value, remainder = divmod(suffix_value, 36)
        characters.append(ALPHABET[remainder])
    return FIRST_CHARACTERS[first_index] + "".join(reversed(characters))

def draw_unique_rank(space, swaps, remaining):
    position = secrets.randbelow(remaining)
    selected = swaps.get(position, position)
    last_position = remaining - 1
    last_value = swaps.get(last_position, last_position)

    if position != last_position:
        swaps[position] = last_value
    else:
        swaps.pop(position, None)

    swaps.pop(last_position, None)
    return selected

def generate_usernames(min_length, max_length, amount):
    capacities = {
        length: 26 * (36 ** (length - 1))
        for length in range(min_length, max_length + 1)
    }

    total_capacity = sum(capacities.values())

    if amount > total_capacity:
        raise ValueError(
            f"Requested {amount:,} usernames, but only {total_capacity:,} unique usernames are possible."
        )

    remaining = capacities.copy()
    swaps = {length: {} for length in capacities}
    usernames = []

    for _ in range(amount):
        weights = {
            length: count * (36 ** (max_length - length))
            for length, count in remaining.items()
            if count
        }
        total_weight = sum(weights.values())
        ticket = secrets.randbelow(total_weight)

        selected_length = None
        for length, weight in weights.items():
            if ticket < weight:
                selected_length = length
                break
            ticket -= weight

        rank = draw_unique_rank(
            capacities[selected_length],
            swaps[selected_length],
            remaining[selected_length]
        )

        usernames.append(username_from_rank(rank, selected_length))
        remaining[selected_length] -= 1

    return usernames

def save_usernames(usernames, filename):
    with open(filename, "w", encoding="utf-8", newline="\n") as file:
        file.write("\n".join(usernames))
        file.write("\n")

def main():
    clear()
    banner()

    print(f"{Colors.GREEN}[+] Configure your generation{Colors.RESET}\n")

    while True:
        try:
            lengths = input(
                f"{Colors.YELLOW}[?] Username length range (e.g. 3 7): {Colors.WHITE}"
            ).split()

            if len(lengths) != 2:
                raise ValueError

            min_length, max_length = map(int, lengths)

            if not (MIN_LENGTH <= min_length <= max_length <= MAX_LENGTH):
                raise ValueError

            break
        except ValueError:
            print(
                f"{Colors.RED}[!] Enter two numbers between "
                f"{MIN_LENGTH} and {MAX_LENGTH}, with the minimum first.{Colors.RESET}"
            )

    capacity = get_capacity(min_length, max_length)
    generation_limit = min(capacity, MAX_GENERATION)

    print(f"{Colors.CYAN}[+] Possible unique usernames: {Colors.WHITE}{capacity:,}{Colors.RESET}")
    print(f"{Colors.CYAN}[+] Generation limit: {Colors.WHITE}{generation_limit:,}{Colors.RESET}")

    amount = ask_integer("Number of usernames", 1, generation_limit)

    filename = input(
        f"{Colors.YELLOW}[?] Output filename [usernames.txt]: {Colors.WHITE}"
    ).strip()

    if not filename:
        filename = "usernames.txt"

    if not filename.lower().endswith(".txt"):
        filename += ".txt"

    print(f"\n{Colors.CYAN}[+] Generating usernames...{Colors.RESET}")

    start = time.perf_counter()

    try:
        usernames = generate_usernames(min_length, max_length, amount)
        elapsed = time.perf_counter() - start
        save_usernames(usernames, filename)
    except OSError as error:
        print(f"\n{Colors.RED}[!] Unable to save the output file: {error}{Colors.RESET}")
        sys.exit(1)
    except ValueError as error:
        print(f"\n{Colors.RED}[!] {error}{Colors.RESET}")
        sys.exit(1)

    print(f"\n{Colors.GREEN}{Colors.BOLD}========== GENERATION COMPLETE =========={Colors.RESET}")
    print(f"{Colors.CYAN}[+] Generated  : {Colors.WHITE}{len(usernames):,}")
    print(f"{Colors.CYAN}[+] Length     : {Colors.WHITE}{min_length}-{max_length}")
    print(f"{Colors.CYAN}[+] Unique     : {Colors.WHITE}100%")
    print(f"{Colors.CYAN}[+] Time       : {Colors.WHITE}{elapsed:.4f}s")
    print(f"{Colors.CYAN}[+] Saved to   : {Colors.GREEN}{os.path.abspath(filename)}")

    print(f"\n{Colors.MAGENTA}========== PREVIEW =========={Colors.RESET}")

    for username in usernames[:15]:
        print(f"{Colors.GREEN}  + {username}{Colors.RESET}")

    if len(usernames) > 15:
        print(f"{Colors.YELLOW}  ... and {len(usernames) - 15:,} more{Colors.RESET}")

    print(f"\n{Colors.CYAN}========================================{Colors.RESET}")

if __name__ == "__main__":
    try:
        main()
    except KeyboardInterrupt:
        print(f"\n{Colors.RED}[!] Operation cancelled.{Colors.RESET}")
        sys.exit(0)
